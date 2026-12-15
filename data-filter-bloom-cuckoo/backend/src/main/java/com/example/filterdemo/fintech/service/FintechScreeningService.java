package com.example.filterdemo.fintech.service;

import com.example.filterdemo.common.RedisKeyView;
import com.example.filterdemo.exception.InvalidRequestException;
import com.example.filterdemo.fintech.config.FintechSeedProperties;
import com.example.filterdemo.fintech.dto.BlockResponse;
import com.example.filterdemo.fintech.dto.FilterStatus;
import com.example.filterdemo.fintech.dto.ScreenResponse;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RLock;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Screens fintech requests with a Bloom filter and an exact authoritative set. */
@Slf4j
@Service
public class FintechScreeningService {

    private static final String METADATA_KEY = "__filter_demo_metadata__";
    private final RBloomFilter<String> bloomFilter;
    private final RMap<String, String> blockedItems;
    private final RLock initializationLock;
    private final String bloomKey;
    private final String blockedKey;
    private final List<String> seededItems;
    private final long expectedInsertions;
    private final double falsePositiveProbability;

    /**
     * Creates the screening service and its Bloom filter.
     *
     * @param expectedInsertions expected number of blocked items
     * @param falsePositiveProbability requested false-positive probability
     * @param seedProperties configured startup identifiers
     * @param redisson shared Redis client
     * @param keyPrefix Redis key namespace
     */
    public FintechScreeningService(
            @Value("${app.fintech.expected-insertions:1000}") final int expectedInsertions,
            @Value("${app.fintech.false-positive-probability:0.01}") final double falsePositiveProbability,
            final FintechSeedProperties seedProperties,
            final RedissonClient redisson,
            @Value("${app.fintech.redis-key-prefix:filter-demo:fintech}") final String keyPrefix) {
        this.bloomKey = keyPrefix + ":bloom";
        this.blockedKey = keyPrefix + ":blocked";
        this.bloomFilter = redisson.getBloomFilter(bloomKey);
        this.blockedItems = redisson.getMap(blockedKey);
        this.initializationLock = redisson.getLock(keyPrefix + ":initialization-lock");
        this.expectedInsertions = expectedInsertions;
        this.falsePositiveProbability = falsePositiveProbability;
        this.seededItems = seedProperties.seededItems();
    }

    /** Seeds demonstration merchant and card bans after construction. */
    @PostConstruct
    public void initializeSeedData() {
        initializationLock.lock();
        try {
            final boolean newFilter = bloomFilter.tryInit(expectedInsertions, falsePositiveProbability);
            if (!newFilter && (bloomFilter.getExpectedInsertions() != expectedInsertions
                    || Double.compare(bloomFilter.getFalseProbability(), falsePositiveProbability) != 0)) {
                throw new IllegalStateException("Existing Redis Bloom filter parameters do not match configuration");
            }
            if (!newFilter && !blockedItems.containsKey(METADATA_KEY)) {
                throw new IllegalStateException("Redis authoritative block list is missing");
            }
            blockedItems.keySet().stream().filter(item -> !METADATA_KEY.equals(item)).forEach(bloomFilter::add);
            seededItems.forEach(item -> insertItem(item, "seed"));
            blockedItems.putIfAbsent(METADATA_KEY, "initialized");
            log.info("Seeded {} fintech items into the Bloom filter", seededItems.size());
        } finally {
            initializationLock.unlock();
        }
    }

    /**
     * Screens a merchant and card hash.
     *
     * @param merchantId merchant identifier
     * @param cardHash hashed card value
     * @return authorization decision with a reason
     */
    public ScreenResponse screen(final String merchantId, final String cardHash) {
        final String merchant = normalize(merchantId);
        final String card = normalize(cardHash);
        if (containsBlockedItem("merchant:" + merchant)) {
            return new ScreenResponse(false, "BANNED_MERCHANT");
        }
        if (containsBlockedItem("card:" + card)) {
            return new ScreenResponse(false, "BANNED_CARD");
        }
        return new ScreenResponse(true, "AUTHORIZED");
    }

    /**
     * Adds a merchant ban, card-hash ban, or both.
     *
     * @param merchantId optional merchant identifier
     * @param cardHash optional card hash
     * @return normalized values and insertion result
     */
    public BlockResponse block(final String merchantId, final String cardHash) {
        final String merchant = normalizeOptional(merchantId);
        final String card = normalizeOptional(cardHash);
        if (merchant == null && card == null) {
            throw new InvalidRequestException("At least one of merchantId or cardHash is required");
        }
        requireBlockList();

        boolean added = false;
        if (merchant != null) {
            final String item = "merchant:" + merchant;
            added = insertItem(item, "added");
        }
        if (card != null) {
            final String item = "card:" + card;
            final boolean cardAdded = insertItem(item, "added");
            added |= cardAdded;
        }
        log.info("Added fintech block-list items; merchantPresent={}, cardPresent={}", merchant != null, card != null);
        return new BlockResponse(merchant, card, added);
    }

    /**
     * Returns seeded items, API-added items, and approximate Bloom cardinality.
     *
     * @return filter status
     */
    public FilterStatus status() {
        final var entries = blockedItems.readAllMap();
        if (!entries.containsKey(METADATA_KEY)) {
            throw new IllegalStateException("Redis authoritative block list is missing");
        }
        return new FilterStatus(entries.entrySet().stream().filter(entry -> entry.getValue().equals("seed"))
                .map(java.util.Map.Entry::getKey).sorted().toList(),
                entries.entrySet().stream().filter(entry -> entry.getValue().equals("added"))
                        .map(java.util.Map.Entry::getKey).sorted().toList(),
                bloomFilter.count());
    }

    /**
     * Returns a read-only view of the Redis keys that back the screening filter.
     *
     * @return Bloom filter parameters and the authoritative block-list entries
     */
    public List<RedisKeyView> redisState() {
        final Map<String, String> bloomProperties = new LinkedHashMap<>();
        bloomProperties.put("expectedInsertions", String.valueOf(bloomFilter.getExpectedInsertions()));
        bloomProperties.put("falseProbability", String.valueOf(bloomFilter.getFalseProbability()));
        bloomProperties.put("sizeBits", String.valueOf(bloomFilter.getSize()));
        bloomProperties.put("hashIterations", String.valueOf(bloomFilter.getHashIterations()));
        bloomProperties.put("approximateCount", String.valueOf(bloomFilter.count()));
        return List.of(
                new RedisKeyView(bloomKey, "Bit array + config hash", "Bloom filter membership bits",
                        bloomProperties, Map.of()),
                new RedisKeyView(blockedKey, "Hash", "Authoritative block list (field = identifier, value = source)",
                        Map.of(), new TreeMap<>(blockedItems.readAllMap())));
    }

    private boolean containsBlockedItem(final String item) {
        final boolean bloomMatch = bloomFilter.contains(item);
        final boolean blocked = blockedItems.containsKey(item);
        requireBlockList();
        if (blocked && !bloomMatch) {
            log.warn("Bloom filter is missing an identifier present in the authoritative block list");
        }
        return blocked;
    }

    private boolean insertItem(final String item, final String source) {
        bloomFilter.add(item);
        return blockedItems.putIfAbsent(item, source) == null;
    }

    private void requireBlockList() {
        if (!blockedItems.containsKey(METADATA_KEY)) {
            throw new IllegalStateException("Redis authoritative block list is missing");
        }
    }

    private String normalizeOptional(final String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return normalize(value);
    }

    private String normalize(final String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
