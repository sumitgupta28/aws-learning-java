package com.example.filterdemo.fintech.service;

import com.example.filterdemo.common.RedisKeyView;
import com.example.filterdemo.exception.InvalidRequestException;
import com.example.filterdemo.fintech.config.FintechSeedProperties;
import com.example.filterdemo.fintech.dto.BlockResponse;
import com.example.filterdemo.fintech.dto.FilterStatus;
import com.example.filterdemo.fintech.dto.RemovalResponse;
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
    private static final String REMOVED_SOURCE = "removed";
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
            blockedItems.readAllMap().entrySet().stream()
                    .filter(entry -> !METADATA_KEY.equals(entry.getKey()))
                    .filter(entry -> !REMOVED_SOURCE.equals(entry.getValue()))
                    .map(Map.Entry::getKey)
                    .forEach(bloomFilter::add);
            seededItems.forEach(this::insertSeedItem);
            blockedItems.putIfAbsent(METADATA_KEY, "initialized");
            log.info("Seeded {} fintech items into the Bloom filter", seededItems.size());
        } finally {
            initializationLock.unlock();
        }
    }

    /**
     * Screens a merchant and card number.
     *
     * @param merchantId merchant identifier
     * @param cardNumber card number
     * @return authorization decision with a reason
     */
    public ScreenResponse screen(final String merchantId, final String cardNumber) {
        final String merchant = normalize(merchantId);
        final String card = normalizeCardNumber(cardNumber);
        if (containsBlockedItem("merchant:" + merchant)) {
            return new ScreenResponse(false, "BANNED_MERCHANT");
        }
        if (containsBlockedItem("card:" + card)) {
            return new ScreenResponse(false, "BANNED_CARD");
        }
        return new ScreenResponse(true, "AUTHORIZED");
    }

    /**
     * Adds a merchant ban, card-number ban, or both.
     *
     * @param merchantId optional merchant identifier
     * @param cardNumber optional card number
     * @return normalized values and insertion result
     */
    public BlockResponse block(final String merchantId, final String cardNumber) {
        final String merchant = normalizeOptional(merchantId);
        final String card = normalizeOptionalCardNumber(cardNumber);
        if (merchant == null && card == null) {
            throw new InvalidRequestException("At least one of merchantId or cardNumber is required");
        }
        initializationLock.lock();
        try {
            requireBlockList();
            boolean added = false;
            if (merchant != null) {
                added = insertApiItem("merchant:" + merchant);
            }
            if (card != null) {
                added |= insertApiItem("card:" + card);
            }
            log.info("Added fintech block-list items; merchantPresent={}, cardPresent={}",
                    merchant != null, card != null);
            return new BlockResponse(merchant, card, added);
        } finally {
            initializationLock.unlock();
        }
    }

    /**
     * Removes a merchant ban, card-number ban, or both by rebuilding the Bloom filter.
     *
     * @param merchantId optional merchant identifier
     * @param cardNumber optional card number
     * @return normalized values and removal result
     */
    public RemovalResponse remove(final String merchantId, final String cardNumber) {
        final String merchant = normalizeOptional(merchantId);
        final String card = normalizeOptionalCardNumber(cardNumber);
        if (merchant == null && card == null) {
            throw new InvalidRequestException("At least one of merchantId or cardNumber is required");
        }

        initializationLock.lock();
        try {
            requireBlockList();
            boolean removed = false;
            if (merchant != null) {
                removed = markRemoved("merchant:" + merchant);
            }
            if (card != null) {
                removed |= markRemoved("card:" + card);
            }
            if (removed) {
                rebuildBloomFilter();
            }
            log.info("Removed fintech block-list items; merchantPresent={}, cardPresent={}, removed={}",
                    merchant != null, card != null, removed);
            return new RemovalResponse(merchant, card, removed);
        } finally {
            initializationLock.unlock();
        }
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
        final String source = blockedItems.get(item);
        final boolean blocked = source != null && !REMOVED_SOURCE.equals(source);
        requireBlockList();
        if (blocked && !bloomMatch) {
            log.warn("Bloom filter is missing an identifier present in the authoritative block list");
        }
        return blocked;
    }

    private void insertSeedItem(final String item) {
        final String existingSource = blockedItems.putIfAbsent(item, "seed");
        if (existingSource == null || !REMOVED_SOURCE.equals(existingSource)) {
            bloomFilter.add(item);
        }
    }

    private boolean insertApiItem(final String item) {
        final String existingSource = blockedItems.put(item, "added");
        bloomFilter.add(item);
        return existingSource == null || REMOVED_SOURCE.equals(existingSource);
    }

    private boolean markRemoved(final String item) {
        final String existingSource = blockedItems.get(item);
        if (existingSource == null || REMOVED_SOURCE.equals(existingSource)) {
            return false;
        }
        blockedItems.put(item, REMOVED_SOURCE);
        return true;
    }

    private void rebuildBloomFilter() {
        bloomFilter.delete();
        if (!bloomFilter.tryInit(expectedInsertions, falsePositiveProbability)) {
            throw new IllegalStateException("Could not rebuild Redis Bloom filter");
        }
        blockedItems.readAllMap().entrySet().stream()
                .filter(entry -> !METADATA_KEY.equals(entry.getKey()))
                .filter(entry -> !REMOVED_SOURCE.equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .forEach(bloomFilter::add);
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

    private String normalizeOptionalCardNumber(final String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return normalizeCardNumber(value);
    }

    private String normalizeCardNumber(final String value) {
        final String cardNumber = value.replaceAll("[\\s-]", "");
        if (!cardNumber.matches("\\d{13,19}") || !passesLuhnCheck(cardNumber)) {
            throw new InvalidRequestException("Card number must contain 13 to 19 digits and pass the Luhn check");
        }
        return cardNumber;
    }

    private boolean passesLuhnCheck(final String cardNumber) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = cardNumber.length() - 1; index >= 0; index--) {
            int digit = cardNumber.charAt(index) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }
}
