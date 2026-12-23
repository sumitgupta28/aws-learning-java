package com.example.eventsourcedpayment.repository;

import com.example.eventsourcedpayment.exceptions.OptimisticConcurrencyException;
import com.example.eventsourcedpayment.exceptions.PersistenceException;
import com.example.eventsourcedpayment.model.PaymentAuthorizationFailed;
import com.example.eventsourcedpayment.model.PaymentAuthorized;
import com.example.eventsourcedpayment.model.PaymentCancelled;
import com.example.eventsourcedpayment.model.PaymentCaptured;
import com.example.eventsourcedpayment.model.PaymentEvent;
import com.example.eventsourcedpayment.model.PaymentInitiated;
import com.example.eventsourcedpayment.model.PaymentRefunded;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Appends immutable payment events to PostgreSQL and reads ordered event streams.
 */
@Repository
public class PostgresEventStore {

    private static final String AGGREGATE_TYPE = "PaymentIntent";
    private static final Map<String, Class<? extends PaymentEvent>> EVENT_TYPES = Map.of(
            PaymentInitiated.class.getSimpleName(), PaymentInitiated.class,
            PaymentAuthorized.class.getSimpleName(), PaymentAuthorized.class,
            PaymentAuthorizationFailed.class.getSimpleName(), PaymentAuthorizationFailed.class,
            PaymentCaptured.class.getSimpleName(), PaymentCaptured.class,
            PaymentRefunded.class.getSimpleName(), PaymentRefunded.class,
            PaymentCancelled.class.getSimpleName(), PaymentCancelled.class);

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Creates the event store.
     *
     * @param jdbcTemplate JDBC access for event rows
     * @param objectMapper JSON serializer for event payloads
     */
    public PostgresEventStore(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Appends an event at a concrete aggregate version.
     *
     * @param event domain event to append
     * @param aggregateVersion next aggregate version
     */
    public void append(PaymentEvent event, long aggregateVersion) {
        final String eventData = serialize(event);
        final String metadata = serialize(Map.of(
                "schemaVersion", 1,
                "aggregateVersion", aggregateVersion));
        try {
            jdbcTemplate.update("""
                            INSERT INTO event_store (
                                event_id,
                                aggregate_type,
                                aggregate_id,
                                aggregate_version,
                                event_type,
                                event_data,
                                metadata,
                                occurred_at
                            )
                            VALUES (?, ?, ?, ?, ?, ?::JSONB, ?::JSONB, ?)
                            """,
                    event.eventId(),
                    AGGREGATE_TYPE,
                    event.paymentId(),
                    aggregateVersion,
                    event.getClass().getSimpleName(),
                    eventData,
                    metadata,
                    Timestamp.from(event.occurredAt()));
        } catch (DuplicateKeyException exception) {
            if (exception.getMessage() != null && exception.getMessage().contains("uq_aggregate_version")) {
                throw new OptimisticConcurrencyException(event.paymentId(), aggregateVersion - 1);
            }
            throw exception;
        }
    }

    /**
     * Reads all events for a payment in aggregate-version order.
     *
     * @param paymentId payment aggregate identifier
     * @return ordered domain events
     */
    public List<PaymentEvent> findByPaymentId(UUID paymentId) {
        return jdbcTemplate.query("""
                        SELECT event_type, event_data
                        FROM event_store
                        WHERE aggregate_type = ?
                          AND aggregate_id = ?
                        ORDER BY aggregate_version
                        """,
                (resultSet, rowNumber) -> deserialize(
                        resultSet.getString("event_type"),
                        resultSet.getString("event_data")),
                AGGREGATE_TYPE,
                paymentId);
    }

    /**
     * Reads a payment event prefix through a requested aggregate version.
     *
     * @param paymentId payment aggregate identifier
     * @param toVersion inclusive aggregate version
     * @return ordered event prefix
     */
    public List<PaymentEvent> findByPaymentIdToVersion(UUID paymentId, long toVersion) {
        return jdbcTemplate.query("""
                        SELECT event_type, event_data
                        FROM event_store
                        WHERE aggregate_type = ?
                          AND aggregate_id = ?
                          AND aggregate_version <= ?
                        ORDER BY aggregate_version
                        """,
                (resultSet, rowNumber) -> deserialize(
                        resultSet.getString("event_type"),
                        resultSet.getString("event_data")),
                AGGREGATE_TYPE,
                paymentId,
                toVersion);
    }

    /**
     * Reads persisted event envelopes for projection processing.
     *
     * @param afterGlobalPosition exclusive global position
     * @param limit maximum rows
     * @return globally ordered stored events
     */
    public List<StoredPaymentEvent> findAfter(long afterGlobalPosition, int limit) {
        return jdbcTemplate.query("""
                        SELECT global_position, aggregate_version, event_type, event_data
                        FROM event_store
                        WHERE global_position > ?
                        ORDER BY global_position
                        LIMIT ?
                        """,
                (resultSet, rowNumber) -> new StoredPaymentEvent(
                        resultSet.getLong("global_position"),
                        resultSet.getLong("aggregate_version"),
                        deserialize(
                                resultSet.getString("event_type"),
                                resultSet.getString("event_data"))),
                afterGlobalPosition,
                limit);
    }

    /**
     * Reads enriched event envelopes for a payment.
     *
     * @param paymentId payment aggregate identifier
     * @return ordered persisted event envelopes
     */
    public List<StoredPaymentEvent> findStoredByPaymentId(UUID paymentId) {
        return jdbcTemplate.query("""
                        SELECT global_position, aggregate_version, event_type, event_data
                        FROM event_store
                        WHERE aggregate_type = ?
                          AND aggregate_id = ?
                        ORDER BY aggregate_version
                        """,
                (resultSet, rowNumber) -> new StoredPaymentEvent(
                        resultSet.getLong("global_position"),
                        resultSet.getLong("aggregate_version"),
                        deserialize(
                                resultSet.getString("event_type"),
                                resultSet.getString("event_data"))),
                AGGREGATE_TYPE,
                paymentId);
    }

    /**
     * Returns the latest immutable event-store position.
     *
     * @return latest position or zero when empty
     */
    public long latestGlobalPosition() {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(global_position), 0) FROM event_store",
                Long.class);
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new PersistenceException("Could not serialize payment event", exception);
        }
    }

    private PaymentEvent deserialize(String eventType, String eventData) {
        final Class<? extends PaymentEvent> eventClass = EVENT_TYPES.get(eventType);
        if (eventClass == null) {
            throw new PersistenceException("Unknown payment event type " + eventType, null);
        }
        try {
            return objectMapper.readValue(eventData, eventClass);
        } catch (JsonProcessingException exception) {
            throw new PersistenceException("Could not deserialize payment event " + eventType, exception);
        }
    }
}
