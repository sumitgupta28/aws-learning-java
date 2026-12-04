package com.example.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.payment.config.ClockConfig;
import com.example.payment.dto.PaymentCommand;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;
import com.example.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs the Flyway migration against real PostgreSQL and checks the idempotency guarantees.
 * Not transactional: the processor relies on its own short transactions (see {@link PaymentProcessor#authorize}).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({PaymentProcessor.class, ClockConfig.class})
@Testcontainers
class PaymentProcessorIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    PaymentProcessor processor;
    @Autowired
    PaymentRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    @Test
    void flywayCreatedPaymentsTable() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version = '1' and success", Integer.class);
        assertThat(applied).isEqualTo(1);
    }

    @Test
    void approvePersistsPayment() {
        Payment payment = processor.authorize(command("order-a", false));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.APPROVED);
        assertThat(repository.findByOrderId("order-a")).isPresent();
    }

    @Test
    void declinePersistsReason() {
        Payment payment = processor.authorize(command("order-b", true));

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.DECLINED);
        assertThat(payment.getFailureReason()).isEqualTo(PaymentProcessor.DECLINE_REASON);
    }

    @Test
    void duplicateRequestReturnsSameTransactionWithoutSecondCharge() {
        Payment first = processor.authorize(command("order-c", false));
        Payment second = processor.authorize(command("order-c", false));

        assertThat(second.getTransactionId()).isEqualTo(first.getTransactionId());
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void databaseRejectsSecondRowForSameIdempotencyKey() {
        processor.authorize(command("order-d", false));
        Instant now = Instant.now();
        Payment clash = Payment.builder()
                .id(UUID.randomUUID()).transactionId("txn_other").orderId("order-d-other")
                .idempotencyKey("order-d").userId("u-1").amount(BigDecimal.TEN).currency("USD")
                .status(PaymentStatus.APPROVED).createdAt(now).updatedAt(now).build();

        assertThatThrownBy(() -> repository.saveAndFlush(clash)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static PaymentCommand command(String orderId, boolean decline) {
        return new PaymentCommand(orderId, "u-1001", new BigDecimal("39.98"), "USD", "tok_visa_4242", orderId, decline);
    }
}
