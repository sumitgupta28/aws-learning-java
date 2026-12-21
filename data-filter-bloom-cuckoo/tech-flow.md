# Bloom Filter and Cuckoo Filter Technical Guide

## Purpose

Bloom and Cuckoo filters are space-efficient probabilistic membership filters. They answer a narrower question than a
database:

> Is this value definitely absent, or might it be present?

They do not replace authoritative storage when the final business decision must be exact. In this project, Redis exact
maps determine the real sanctions and seat-hold state, while the filters provide compact membership acceleration and
demonstrate the different deletion and load behaviors.

## Core vocabulary

| Term | Meaning |
|---|---|
| False negative | The filter says absent even though the item is present |
| False positive | The filter says present even though the item is absent |
| Capacity | Expected number of insertions the filter is sized to support |
| Load factor | Occupied capacity relative to total available filter capacity |
| Bit | Single 0/1 position in a Bloom filter's bit array |
| Fingerprint | Short hash-derived representation stored in a Cuckoo filter |
| Authoritative store | Exact state used to confirm a positive and make the final decision |

Both filters aim to provide no false negatives when constructed, populated, and maintained correctly. A positive is
normally interpreted as “possibly present” and is confirmed by exact storage when correctness matters.

## High-level comparison

| Dimension | Bloom filter | Cuckoo filter |
|---|---|---|
| Stored representation | Bit array | Buckets containing short fingerprints |
| Positive result | Possibly present | Possibly present |
| Negative result | Definitely absent | Definitely absent |
| Native deletion | No | Yes |
| Insertion at high load | False-positive rate degrades gradually | Insertion can fail because of relocation |
| Typical lookup | Check `k` bit positions | Check two candidate buckets |
| Duplicate handling | Re-adding sets existing bits | Duplicates require policy and consume capacity |
| Best suited to | Large, mostly append-only sets | Dynamic sets with frequent deletion or expiration |
| Rebuild need | Required if ordinary Bloom bits must represent removals safely | Not normally needed for deletion, but useful for recovery |

---

# 1. Bloom Filter

## How a Bloom filter works

A Bloom filter uses:

- A bit array of `m` bits initialized to zero.
- `k` independent hash functions.
- An expected insertion count `n`.
- A chosen false-positive probability `p`.

### Insertion

To insert `x`:

1. Hash `x` with each of the `k` hash functions.
2. Map every hash result to one of `m` bit positions.
3. Set all `k` positions to `1`.

Example:

```text
Bit array: 0 0 0 0 0 0 0 0 0 0 0 0
Hash positions for "merchant-123": 2, 5, 9
After insert: 0 0 1 0 0 1 0 0 0 1 0 0
```

Bits are shared. One bit may participate in membership tests for many different values.

### Lookup

To test `x`:

1. Calculate the same `k` positions.
2. Check every position.
3. If any position is `0`, `x` is definitely absent.
4. If all positions are `1`, `x` is possibly present.

```mermaid
flowchart LR
    X[Value x] --> H[Hash k ways]
    H --> B[Check k bit positions]
    B -->|Any bit is 0| A[Definitely absent]
    B -->|All bits are 1| P[Possibly present]
    P --> E[Check exact authoritative store]
```

“All bits are 1” does not prove membership because unrelated inserted values may have set those positions.

## Approximate false-positive math

With an `m`-bit array and `n` inserted values, the probability that a tested bit remains zero is approximately:

```text
(1 - 1/m)^(kn)
```

The approximate false-positive probability is:

```text
p ≈ (1 - e^(-kn/m))^k
```

An optimal hash count is approximately:

```text
k = (m/n) ln(2)
```

The trade-off is direct:

- Larger `m` lowers false positives.
- More entries with a fixed `m` raise false positives.
- More hash work can increase lookup cost.

The Redis `RBloomFilter` implementation receives the expected count and target false-positive probability and derives
its size and hash count.

## Why an ordinary Bloom filter cannot delete

Suppose `A` and `B` share bit 5:

```text
A sets: 2, 5, 9
B sets: 5, 7, 11
```

If deleting `A` clears bits 2, 5, and 9, bit 5 is also required by `B`. A later lookup of `B` sees a zero and produces
the forbidden false negative. The filter cannot know from the bit array which inserted values still need each shared
bit.

Deletion variants exist, such as counting Bloom filters, but they store a counter per position instead of one bit and
consume more memory. Periodic rebuilds are another option when deletion is rare.

## Bloom flow in this project

The fintech feature uses:

- `RBloomFilter<String>` for compact approximate membership.
- `RMap<String, String>` as the authoritative block list.
- Entries such as `merchant:merchant-fraud-001` and `card:<card-number>`.
- A distributed initialization lock.
- Tombstones marked as `removed`.

```mermaid
flowchart TD
    Request[Screen merchant and card number] --> Normalize
    Normalize --> B1{Bloom says merchant possible?}
    B1 -->|No| C1[Continue]
    B1 -->|Yes| M1[Check exact Redis map]
    M1 -->|Confirmed active ban| BlockedM[Reject merchant]
    M1 -->|False positive or removed| C1
    C1 --> B2{Bloom says card possible?}
    B2 -->|No| Authorized[Authorized]
    B2 -->|Yes| M2[Check exact Redis map]
    M2 -->|Confirmed active ban| BlockedC[Reject card]
    M2 -->|False positive or removed| Authorized
```

In this implementation, `screen` always checks exact map state for the final block decision. This makes the demo
educationally safe but means it does not eliminate the Redis lookup on a positive. In a classic cache-like use, a Bloom
negative would avoid the expensive exact store lookup.

## Bloom deletion in this project

The project adds a practical rebuild-based removal strategy:

1. Mark the exact Redis entry as `removed`.
2. Acquire the initialization lock.
3. Delete the existing Bloom filter.
4. Initialize it again with the configured parameters.
5. Add every non-removed exact entry.
6. Release the lock.

Advantages:

- Shared bits are never cleared directly.
- Removed entries no longer participate in the rebuilt filter.
- Seed removals survive restart because tombstones remain in the exact map.
- Adding the same value again changes its state from `removed` to active.

Costs:

- Rebuild is `O(n)`.
- Writes are temporarily serialized by the Redis lock.
- During deletion/rebuild, readers still need coordinated error and availability behavior.
- Very large filters should use a versioned key plus atomic pointer/swap design rather than deleting the live filter.

---

# 2. Cuckoo Filter

## How a Cuckoo filter works

A Cuckoo filter stores a short fingerprint instead of the original key. It maintains buckets and gives every key two
candidate buckets:

```text
i1 = hash(key)
fingerprint = hashFingerprint(key)
i2 = i1 XOR hash(fingerprint)
```

This construction matters because, given the stored fingerprint and one bucket index, the alternate bucket can be
computed without recovering the original key.

### Insertion

To insert `x`:

1. Calculate its fingerprint.
2. Calculate candidate buckets 1 and 2.
3. If either bucket has space, store the fingerprint.
4. If both are full, choose one of the buckets and evict (“kick”) an existing fingerprint.
5. Move the evicted fingerprint to its alternate bucket.
6. Continue bounded relocation attempts.
7. If no free slot is found, reject the insertion or expand/rebuild the filter.

```mermaid
flowchart TD
    X[Insert key] --> F[Calculate fingerprint]
    F --> B[Calculate two buckets]
    B --> S{Any slot free?}
    S -->|Yes| Add[Store fingerprint]
    S -->|No| Kick[Evict a fingerprint]
    Kick --> Alt[Move eviction to alternate bucket]
    Alt --> Loop{Free slot or iteration limit?}
    Loop -->|Free| Done[Insertion succeeds]
    Loop -->|Limit reached| Full[Insertion fails / filter needs resize]
```

### Lookup

To look up `x`:

1. Calculate its fingerprint and two candidate buckets.
2. Check both buckets for the fingerprint.
3. If absent from both, `x` is definitely absent.
4. If found, `x` is possibly present.

Lookup is usually localized to two bucket reads, which can provide good cache locality.

### Deletion

Deletion checks the two candidate buckets and removes one matching fingerprint. That is why Cuckoo filters are a natural
fit for temporary membership such as active holds and sessions.

## Cuckoo false positives

The original key is not stored. Two distinct keys can have the same fingerprint and candidate buckets, so a lookup can
produce a false positive. Longer fingerprints generally lower the false-positive probability but consume more memory.

The demo still uses an exact Redis reservation map for final seat availability.

## Cuckoo duplicate behavior

Duplicates are important:

- If the same key is inserted twice, deleting once may remove only one fingerprint.
- If a fingerprint is shared by different values, deletion ambiguity can be dangerous without carefully tracked counts
  or application constraints.
- Redis Cuckoo filters may support duplicate insertion policies; the application should define intended semantics.

The ticketing service prevents duplicate logical holds with its distributed lock and authoritative map.

## Cuckoo flow in this project

The ticketing feature uses:

- `RCuckooFilter<String>` for current held-seat fingerprints.
- `RMap<String, String>` for exact `HELD` and `SOLD` state.
- A distributed Redis lock.
- A dirty marker used to detect interrupted multi-step updates.
- A 30-second hold expiration scheduler.

### Hold

1. Normalize and validate seat ID.
2. Lock ticketing state.
3. Expire old holds.
4. Check exact seat state.
5. Mark the map dirty.
6. Add seat to the Cuckoo filter.
7. Conditionally add the exact `HELD` record.
8. Clear the dirty marker.

### Release

1. Confirm that an exact active hold exists.
2. Remove exact state conditionally.
3. Remove the seat fingerprint from the Cuckoo filter.
4. Return `AVAILABLE`.

### Confirm

1. Read an active hold.
2. Change exact state from `HELD` to `SOLD`.
3. Remove the temporary Cuckoo membership.
4. Keep the seat sold in exact Redis state.

### Expire

The scheduler checks every five seconds. Expired holds are removed from the exact map and the Cuckoo filter.

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE
    AVAILABLE --> HELD: Hold + Cuckoo add
    HELD --> AVAILABLE: Release + Cuckoo delete
    HELD --> AVAILABLE: Expire + Cuckoo delete
    HELD --> SOLD: Confirm + Cuckoo delete
```

## Recovery in this project

Filter and map updates are separate Redis operations. The service sets a dirty marker before the compound change. If a
subsequent request sees the marker, it rebuilds the Cuckoo filter from exact `HELD` records. Startup also recreates the
filter from authoritative state.

This protects the demo from common interrupted-update drift, but it is not equivalent to a multi-resource transaction.

---

# 3. Business use cases

## Bloom filter use cases

### LSM-tree and database read avoidance

Cassandra, RocksDB, LevelDB, and similar storage engines can use Bloom filters to identify SSTables that definitely do
not contain a key. A negative skips disk reads; a positive triggers an exact table lookup.

### Event and request deduplication

For append-only event streams, a Bloom filter can quickly identify IDs that are probably already seen. A positive is
confirmed in durable idempotency storage.

### Malicious URL or domain screening

A compact filter can reject or escalate values that might belong to a known-danger list. High-risk decisions should be
confirmed against the exact threat database.

### Web crawler visited URLs

The crawler asks whether a URL has likely been visited. A false positive skips a page, so the acceptable data-loss
trade-off must be explicitly measured. Exact storage can be used for important discovery domains.

### Cache membership

A Bloom filter can avoid cache index lookups when an object is definitely absent. This is useful when cache misses are
expensive and occasional false positives only trigger extra work.

### Password breach pre-screening

A service can check a compact corpus for a likely breached-password hash before querying a hardened exact service.
Privacy, credential handling, and false-positive UX still require careful design.

### Fraud and sanctions pre-screening

As in this project, merchant, card, account, or device identifiers can be screened before an exact compliance lookup.
A positive may route to review; a negative can avoid unnecessary exact-store work.

## Cuckoo filter use cases

### Temporary inventory reservations

Seat, room, ticket, or stock holds are added and deleted frequently. The Cuckoo filter tracks dynamic approximate
membership, while exact inventory prevents overbooking.

### Session and token tracking

Active session IDs, revocation candidates, or anti-replay nonce sets need removal when sessions expire. Exact token
state should remain authoritative for authentication.

### Cache admission and eviction

Admission policies can track which recently seen objects should be eligible for cache retention, then remove stale
entries. A false positive may only cause an extra admission action.

### Rate-limit candidate tracking

A filter can quickly identify repeated IPs or users that might need detailed rate-limit state. The counter store still
decides quota.

### Dynamic deduplication windows

Deduplication systems with a bounded time window need old IDs deleted or replaced. Cuckoo filters fit better than
ordinary Bloom filters when the window changes continuously.

### Network packet or IoT duplicate detection

Short-lived message IDs can be inserted, detected, and removed after acknowledgement. Fingerprint collisions only
produce an approximate positive until confirmed.

## When not to use either filter

Do not make the probabilistic structure the only source of truth when:

- A false positive causes financial loss, wrongful denial, or security rejection without review.
- A false negative is unacceptable and the filter cannot be maintained consistently.
- The data set is small enough for an exact set with acceptable latency.
- The business requires enumeration, ordering, or retrieving values.
- Audit, regulatory, and correction requirements demand durable exact history.

---

# 4. Choosing between Bloom and Cuckoo

```mermaid
flowchart TD
    Start[Membership workload] --> D{Frequent deletions?}
    D -->|Yes| C[Cuckoo filter]
    D -->|No| F[How large and how strict?]
    F -->|Mostly append-only| B[Bloom filter]
    F -->|Very low false-positive target and dynamic load| C
    B --> A1{Can occasional positive be confirmed?}
    C --> A2{Can insertion fail at capacity?}
    A1 -->|No| Exact1[Use exact structure or durable index]
    A1 -->|Yes| UseB[Use Bloom + exact verification]
    A2 -->|No| Exact2[Resize, partition, or use exact structure]
    A2 -->|Yes| UseC[Use Cuckoo + exact verification]
```

Select a Bloom filter when the workload is mostly insert-only and smooth capacity degradation is acceptable. Select a
Cuckoo filter when deletion/expiry is a core operation and the application can handle insertion failure near full load.

---

# 5. Scenario-based interview questions and answers

## Bloom filter questions

### 1. What are the possible answers from a Bloom filter?

“Definitely absent” or “possibly present.” A positive is not proof that the item was inserted because unrelated entries
may set all tested bits.

### 2. Can a Bloom filter produce false negatives?

With correct hash behavior, initialization, and no unsafe deletion, no. False negatives can be introduced by deleting
shared bits, parameter mismatches, data corruption, partial rebuild, or querying with different serialization.

### 3. What happens as the filter fills?

The bit array becomes denser and the false-positive rate increases gradually. The filter usually does not fail
insertion because there is no table-full event; it becomes less selective.

### 4. Why can't one bit be cleared when deleting a value?

Another inserted value may rely on the same bit. Clearing it would make the second value test negative.

### 5. What is the advantage of a counting Bloom filter?

It stores a counter per position, allowing a delete to decrement counters and clear a bit only at zero. The trade-off
is significantly higher memory and counter-overflow handling.

### 6. How are the bit-array size and hash count selected?

They are based on expected insertions and target false-positive probability. Too few bits or too many inserted items
raise false positives; a non-optimal hash count wastes work or misses the best probability.

### 7. How should the application handle a positive?

Confirm it with an exact store when the outcome affects correctness, such as database lookup, sanctions review, or
authorization. A false positive should only create extra work or a safe review path.

### 8. Scenario: a sanctions filter returns positive for a safe merchant. What do you do?

Return `POSSIBLE_MATCH` internally and query the authoritative block list. If the merchant is absent, authorize or
continue normal risk checks. Never reject solely because the approximate filter matched.

### 9. Scenario: a Bloom filter has reached twice its expected count. What are the options?

Accept the measured higher false-positive rate, rebuild with a larger version, rotate generations, partition into
multiple filters, or move to a data structure with explicit capacity controls.

### 10. Why serialize or normalize values before hashing?

Different byte representations of the same value produce different hashes. The filter and exact store must use the
same normalization, such as lowercase merchant IDs or canonical card identifiers.

## Cuckoo filter questions

### 11. Why does a Cuckoo filter store fingerprints instead of full keys?

Fingerprints reduce memory. Two candidate bucket indexes can be derived from the key/fingerprint relationship while
retaining bounded false-positive behavior.

### 12. How are the two candidate buckets related?

The second bucket is derived from the first using an XOR relationship with a hash of the fingerprint. This allows an
evicted fingerprint to find its alternate bucket without storing the original key.

### 13. What is cuckoo eviction?

When both candidate buckets are full, an existing fingerprint is moved to its alternate bucket. That move can cascade
until a free slot appears or the relocation limit is reached.

### 14. What happens near 90–95% load?

Relocation chains become longer and insertion latency/failure probability rises. The application needs a capacity
reserve, resizing, sharding, or explicit insertion-failure handling.

### 15. Can a Cuckoo filter delete a value?

Yes, by finding and removing its matching fingerprint from either candidate bucket. Exact state should still confirm
important deletes when fingerprint collisions are possible.

### 16. Why are duplicate keys tricky?

One key may consume multiple fingerprints, and a single deletion may not remove all occurrences. The application needs
a defined duplicate policy or can reject duplicates through exact state.

### 17. Scenario: a seat is in exact state but absent from the Cuckoo filter. What happens?

The exact state must remain authoritative. The ticketing service logs the inconsistency and rejects double hold. A
dirty-marker or repair process rebuilds the filter from exact held seats.

### 18. Scenario: the Cuckoo filter says a seat is held, but exact state says available. What happens?

Treat it as a false positive or stale filter state. Exact state decides availability, while monitoring/repair removes
or rebuilds stale membership.

### 19. Why use a distributed lock in the ticketing demo?

Filter insertion/deletion and exact map updates are separate operations. The lock serializes seat transitions across
instances and prevents two callers from both seeing a seat as available.

### 20. How would Cuckoo filter insertion failure be handled in production?

Return a capacity error, retry after resize/rebalance, route to an exact-only fallback, or provision a larger filter
before it approaches the relocation threshold. The service must not silently report availability without recording
state.

## Cross-cutting scenario questions

### 21. Why use both a filter and an exact Redis map?

The filter provides compact, fast membership or educational acceleration; the exact map makes final business state
deterministic and supports enumeration, recovery, timestamps, and corrections.

### 22. Which filter is better for a dynamic seat hold?

Cuckoo, because holds are temporary and deletion is required. Ordinary Bloom clearing would cause false negatives and
potential double booking.

### 23. Which filter is better for an append-only blocklist?

Bloom is often suitable when the list is large, corrections are rare, and positives go through exact verification.

### 24. Which structure should own authentication decisions?

Neither probabilistic filter alone. Security and financial decisions require exact authoritative state, revocation
rules, audit logs, and a safe response to filter/storage failures.

### 25. What if Redis is unavailable?

The system should fail closed or follow an explicitly designed degraded mode. For sanctions, authorization must not be
silently granted just because the filter cannot be queried. For ticketing, do not promise a hold without durable exact
state.

### 26. How are filters tested?

Test definitely-absent and known-present cases, controlled false-positive expectations, capacity thresholds, deletion,
restart/rebuild, concurrency, duplicate behavior, corrupted/missing authoritative state, and multi-instance recovery.

### 27. How do you monitor them?

Track approximate count, configured capacity, false-positive confirmations, insertion failures, rebuild count/time,
deletion count, dirty-marker frequency, Redis failures, and divergence between filter and authoritative state.

### 28. Why can an increase in false positives hurt even if correctness is exact?

Every false positive triggers more exact-store work, latency, cost, and possibly additional review. At very high
false-positive rates, the filter stops saving meaningful work.

### 29. What is the effect of a non-deterministic hash implementation across restarts?

Existing bits or fingerprints would not be queried using the same positions, causing false negatives. Hashing,
serialization, Redis filter parameters, and application versions must remain compatible or trigger a rebuild.

### 30. If you had to choose one for a service without exact storage, what would change?

The design requirements must be weakened explicitly or the filter should be replaced. Without exact storage, a Bloom
false positive directly becomes a business false positive, and Cuckoo insertion/collision behavior cannot be resolved.
That is acceptable only where approximate membership itself is the intended product behavior.
