package com.example.payment.service;

import com.example.payment.dto.PaymentCommand;
import com.example.payment.model.Payment;
import com.example.payment.model.PaymentStatus;
import com.example.payment.repository.PaymentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Authorizes payments with database-backed idempotency. The unique constraint on
 * {@code payments.idempotency_key} is the real guard: a gRPC retry or a duplicate request with the
 * same key returns the stored record instead of creating (charging) a second one.
 */
@Slf4j
@Service
public class PaymentProcessor {

    static final String DECLINE_REASON = "Card declined by issuer (simulated insufficient funds)";

    private final PaymentRepository repository;
    private final Clock clock;

    public PaymentProcessor(PaymentRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return repository.findByIdempotencyKey(idempotencyKey);
    }

    public Optional<Payment> findByOrderId(String orderId) {
        return repository.findByOrderId(orderId);
    }

    /**
     * Not {@code @Transactional} on purpose: {@code saveAndFlush} runs in its own transaction, so when a
     * concurrent duplicate loses the unique-constraint race we can still re-read the winner.
     */
    public Payment authorize(PaymentCommand command) {
        Optional<Payment> existing = repository.findByIdempotencyKey(command.idempotencyKey());
        if (existing.isPresent()) {
            log.info("Duplicate payment request for idempotencyKey={}, returning transactionId={}",
                    command.idempotencyKey(), existing.get().getTransactionId());
            return existing.get();
        }

        Instant now = clock.instant();
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .transactionId("txn_" + UUID.randomUUID().toString().replace("-", ""))
                .orderId(command.orderId())
                .idempotencyKey(command.idempotencyKey())
                .userId(command.userId())
                .amount(command.amount())
                .currency(command.currency())
                .status(command.decline() ? PaymentStatus.DECLINED : PaymentStatus.APPROVED)
                .failureReason(command.decline() ? DECLINE_REASON : null)
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            Payment saved = repository.saveAndFlush(payment);
            log.info("Payment {} for order {}: {}", saved.getTransactionId(), saved.getOrderId(), saved.getStatus());
            return saved;
        } catch (DataIntegrityViolationException e) {
            log.info("Concurrent duplicate for idempotencyKey={}, returning stored payment", command.idempotencyKey());
            return repository.findByIdempotencyKey(command.idempotencyKey()).orElseThrow(() -> e);
        }
    }
}
