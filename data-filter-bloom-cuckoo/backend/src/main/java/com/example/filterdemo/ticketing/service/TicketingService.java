package com.example.filterdemo.ticketing.service;

import com.example.filterdemo.common.RedisKeyView;
import com.example.filterdemo.exception.RequestConflictException;
import com.example.filterdemo.exception.ResourceNotFoundException;
import com.example.filterdemo.ticketing.dto.SeatResponse;
import com.example.filterdemo.ticketing.dto.SeatStatus;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.CuckooFilterInfo;
import org.redisson.api.RCuckooFilter;
import org.redisson.api.RLock;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** Manages twenty seats with a Cuckoo filter for temporary holds and exact state. */
@Slf4j
@Service
public class TicketingService {

    /** All valid seat identifiers in display order. */
    public static final List<String> SEAT_IDS = List.copyOf(IntStream.range(0, 20)
            .mapToObj(index -> (index < 10 ? "A" : "B") + (index % 10 + 1))
            .toList());
    /** Maximum lifetime of a temporary seat hold. */
    public static final Duration HOLD_DURATION = Duration.ofSeconds(30);

    private final Clock clock;
    private static final String METADATA_KEY = "__metadata__";
    private static final String DIRTY_KEY = "__filter_dirty__";
    private final RCuckooFilter<String> heldSeats;
    private final RMap<String, String> reservationState;
    private final RLock stateLock;
    private final String filterKey;
    private final String seatsKey;

    /**
     * Creates the ticketing service.
     *
     * @param clock clock used for deterministic hold expiration
     * @param redisson shared Redis client
     * @param keyPrefix Redis key namespace for ticketing
     */
    public TicketingService(final Clock clock, final RedissonClient redisson,
                            @Value("${app.ticketing.redis-key-prefix:filter-demo:ticketing}") final String keyPrefix) {
        this.clock = clock;
        this.filterKey = keyPrefix + ":holds";
        this.seatsKey = keyPrefix + ":seats";
        this.heldSeats = redisson.getCuckooFilter(filterKey);
        this.reservationState = redisson.getMap(seatsKey);
        this.stateLock = redisson.getLock(keyPrefix + ":lock");
    }

    /** Initializes or rebuilds the filter from the authoritative seat state. */
    @PostConstruct
    public void initialize() {
        withLock(() -> {
            if (heldSeats.isExists() && !reservationState.containsKey(METADATA_KEY)) {
                throw new IllegalStateException("Redis authoritative seat state is missing");
            }
            reservationState.putIfAbsent(METADATA_KEY, "initialized");
            rebuildFilter();
            return null;
        });
    }

    /**
     * Places a thirty-second hold if the seat is available.
     *
     * @param seatId seat identifier
     * @return updated seat state
     */
    public SeatResponse hold(final String seatId) {
        final String normalizedSeatId = validateSeatId(seatId);
        return withLock(() -> {
            requireSeatState();
            final Instant now = clock.instant();
            expireHoldsAt(now);
            final boolean filterMatch = heldSeats.exists(normalizedSeatId);
            final SeatState current = readState(normalizedSeatId);
            if (current != null) {
                if (!filterMatch && current.status() == SeatStatus.HELD) {
                    log.warn("Cuckoo filter is missing held seat {}", normalizedSeatId);
                }
                throw new RequestConflictException("Seat " + normalizedSeatId + " is already held or sold");
            }
            reservationState.put(DIRTY_KEY, "true");
            if (!heldSeats.add(normalizedSeatId)) {
                throw new RequestConflictException("Cuckoo filter capacity was reached for seat " + normalizedSeatId);
            }
            final SeatState state = new SeatState(SeatStatus.HELD, now, now.plus(HOLD_DURATION));
            if (reservationState.putIfAbsent(normalizedSeatId, encodeState(state)) != null) {
                throw new RequestConflictException("Seat " + normalizedSeatId + " is already held or sold");
            }
            reservationState.remove(DIRTY_KEY);
            log.info("Held seat {} until {}", normalizedSeatId, state.expiresAt());
            return toResponse(normalizedSeatId, state, now);
        });
    }

    /**
     * Releases a temporary hold. Sold seats cannot be released.
     *
     * @param seatId seat identifier
     * @return available seat state
     */
    public SeatResponse release(final String seatId) {
        final String normalizedSeatId = validateSeatId(seatId);
        return withLock(() -> {
            requireSeatState();
            final Instant now = clock.instant();
            expireHoldsAt(now);
            final SeatState state = readState(normalizedSeatId);
            if (state == null) {
                throw new ResourceNotFoundException("Seat " + normalizedSeatId + " has no active hold");
            }
            if (state.status() == SeatStatus.SOLD) {
                throw new RequestConflictException("Sold seat " + normalizedSeatId + " cannot be released");
            }
            reservationState.put(DIRTY_KEY, "true");
            if (!reservationState.remove(normalizedSeatId, encodeState(state))) {
                throw new RequestConflictException("Seat " + normalizedSeatId + " changed; retry the request");
            }
            heldSeats.remove(normalizedSeatId);
            reservationState.remove(DIRTY_KEY);
            log.info("Released hold for seat {}", normalizedSeatId);
            return availableResponse(normalizedSeatId);
        });
    }

    /**
     * Confirms an unexpired hold as sold and removes its temporary Cuckoo entry.
     *
     * @param seatId held seat identifier
     * @return sold seat state
     */
    public SeatResponse confirm(final String seatId) {
        final String normalizedSeatId = validateSeatId(seatId);
        return withLock(() -> {
            requireSeatState();
            final Instant now = clock.instant();
            expireHoldsAt(now);
            final SeatState state = readState(normalizedSeatId);
            if (state == null) {
                throw new ResourceNotFoundException("Seat " + normalizedSeatId + " has no active hold");
            }
            if (state.status() == SeatStatus.SOLD) {
                throw new RequestConflictException("Seat " + normalizedSeatId + " is already sold");
            }
            final SeatState sold = new SeatState(SeatStatus.SOLD, state.heldAt(), null);
            reservationState.put(DIRTY_KEY, "true");
            if (!reservationState.replace(normalizedSeatId, encodeState(state), encodeState(sold))) {
                throw new RequestConflictException("Seat " + normalizedSeatId + " changed; retry the request");
            }
            heldSeats.remove(normalizedSeatId);
            reservationState.remove(DIRTY_KEY);
            log.info("Confirmed and sold seat {}", normalizedSeatId);
            return toResponse(normalizedSeatId, sold, now);
        });
    }

    /**
     * Returns a snapshot of all A1-A10 and B1-B10 seats.
     *
     * @return twenty ordered seat states
     */
    public List<SeatResponse> seats() {
        return withLock(() -> {
            requireSeatState();
            final Instant now = clock.instant();
            expireHoldsAt(now);
            return SEAT_IDS.stream().map(seatId -> {
                final SeatState state = readState(seatId);
                return state == null ? availableResponse(seatId) : toResponse(seatId, state, now);
            }).toList();
        });
    }

    /** Expires stale holds when invoked by the scheduling component. */
    public void expireHolds() {
        withLock(() -> {
            requireSeatState();
            final int expiredCount = expireHoldsAt(clock.instant());
            if (expiredCount > 0) {
                log.info("Expired {} temporary seat hold(s)", expiredCount);
            }
            return null;
        });
    }

    /**
     * Returns a read-only view of the Redis keys that back seat holds, without taking the booking lock.
     *
     * @return Cuckoo filter statistics and the authoritative seat-state entries
     */
    public List<RedisKeyView> redisState() {
        final Map<String, String> filterProperties = new LinkedHashMap<>();
        if (heldSeats.isExists()) {
            final CuckooFilterInfo info = heldSeats.getInfo();
            filterProperties.put("sizeBytes", String.valueOf(info.getSize()));
            filterProperties.put("buckets", String.valueOf(info.getNumberOfBuckets()));
            filterProperties.put("subFilters", String.valueOf(info.getNumberOfFilters()));
            filterProperties.put("insertedItems", String.valueOf(info.getNumberOfInsertedItems()));
            filterProperties.put("deletedItems", String.valueOf(info.getNumberOfDeletedItems()));
            filterProperties.put("bucketSize", String.valueOf(info.getBucketSize()));
            filterProperties.put("maxIterations", String.valueOf(info.getMaxIterations()));
        }
        return List.of(
                new RedisKeyView(filterKey, "RedisBloom Cuckoo filter (CF.*)", "Fingerprints of currently held seats",
                        filterProperties, Map.of()),
                new RedisKeyView(seatsKey, "Hash",
                        "Authoritative seat state (field = seat, value = status|heldAt|expiresAt)",
                        Map.of(), new TreeMap<>(reservationState.readAllMap())));
    }

    private int expireHoldsAt(final Instant now) {
        int expiredCount = 0;
        for (Map.Entry<String, String> entry : reservationState.readAllMap().entrySet()) {
            if (METADATA_KEY.equals(entry.getKey()) || DIRTY_KEY.equals(entry.getKey())) {
                continue;
            }
            final SeatState state = decodeState(entry.getValue());
            if (state.status() == SeatStatus.HELD && !state.expiresAt().isAfter(now)) {
                reservationState.put(DIRTY_KEY, "true");
                if (reservationState.remove(entry.getKey(), entry.getValue())) {
                    heldSeats.remove(entry.getKey());
                    expiredCount++;
                }
                reservationState.remove(DIRTY_KEY);
            }
        }
        return expiredCount;
    }

    private SeatResponse toResponse(final String seatId, final SeatState state, final Instant now) {
        final long countdown = state.status() == SeatStatus.HELD
                ? Math.max(0, Duration.between(now, state.expiresAt()).getSeconds()) : 0;
        return new SeatResponse(seatId, state.status(), countdown, state.heldAt(), state.expiresAt());
    }

    private SeatResponse availableResponse(final String seatId) {
        return new SeatResponse(seatId, SeatStatus.AVAILABLE, 0, null, null);
    }

    private String validateSeatId(final String seatId) {
        final String normalized = seatId == null ? "" : seatId.trim().toUpperCase(Locale.ROOT);
        if (!SEAT_IDS.contains(normalized)) {
            throw new ResourceNotFoundException("Seat '" + seatId + "' is outside A1-A10 and B1-B10");
        }
        return normalized;
    }

    private <T> T withLock(final Supplier<T> action) {
        stateLock.lock();
        try {
            return action.get();
        } finally {
            stateLock.unlock();
        }
    }

    private void requireSeatState() {
        if (!reservationState.containsKey(METADATA_KEY)) {
            throw new IllegalStateException("Redis authoritative seat state is missing");
        }
        if (reservationState.containsKey(DIRTY_KEY)) {
            rebuildFilter();
        }
    }

    private void rebuildFilter() {
        reservationState.put(DIRTY_KEY, "true");
        final Map<String, String> saved = reservationState.readAllMap();
        heldSeats.delete();
        heldSeats.init(32);
        for (final Map.Entry<String, String> entry : saved.entrySet()) {
            if (!METADATA_KEY.equals(entry.getKey()) && !DIRTY_KEY.equals(entry.getKey())
                    && decodeState(entry.getValue()).status() == SeatStatus.HELD && !heldSeats.add(entry.getKey())) {
                throw new IllegalStateException("Unable to rebuild Cuckoo filter");
            }
        }
        reservationState.remove(DIRTY_KEY);
    }

    private SeatState readState(final String seatId) {
        final String value = reservationState.get(seatId);
        return value == null ? null : decodeState(value);
    }

    private String encodeState(final SeatState state) {
        return state.status().name() + "|" + state.heldAt() + "|"
                + (state.expiresAt() == null ? "" : state.expiresAt());
    }

    private SeatState decodeState(final String value) {
        final String[] fields = value.split("\\|", -1);
        if (fields.length != 3) {
            throw new IllegalStateException("Invalid stored seat state");
        }
        final SeatStatus status = SeatStatus.valueOf(fields[0]);
        final Instant heldAt = Instant.parse(fields[1]);
        if (status == SeatStatus.HELD && !fields[2].isEmpty()) {
            return new SeatState(status, heldAt, Instant.parse(fields[2]));
        }
        if (status == SeatStatus.SOLD && fields[2].isEmpty()) {
            return new SeatState(status, heldAt, null);
        }
        throw new IllegalStateException("Invalid stored seat state");
    }

    private record SeatState(SeatStatus status, Instant heldAt, Instant expiresAt) {
    }
}
