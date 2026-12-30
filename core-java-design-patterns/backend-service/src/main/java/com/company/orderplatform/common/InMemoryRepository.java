package com.company.orderplatform.common;

import java.util.Optional;

/**
 * Minimal repository contract used by the in-memory reference implementation.
 *
 * @param <T> aggregate type
 */
public interface InMemoryRepository<T> {

    /**
     * Saves an aggregate.
     *
     * @param aggregate aggregate to save
     * @return saved aggregate
     */
    T save(T aggregate);

    /**
     * Finds an aggregate by identifier.
     *
     * @param id aggregate identifier
     * @return matching aggregate or empty
     */
    Optional<T> findById(String id);
}
