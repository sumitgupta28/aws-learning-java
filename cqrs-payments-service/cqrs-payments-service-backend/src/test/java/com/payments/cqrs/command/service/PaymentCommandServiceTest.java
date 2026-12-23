package com.payments.cqrs.command.service;

import com.payments.cqrs.command.dto.AuthorizePaymentRequest;
import com.payments.cqrs.command.dto.PaymentCommandResponse;
import com.payments.cqrs.command.exceptions.IdempotencyConflictException;
import com.payments.cqrs.command.exceptions.OptimisticConcurrencyException;
import com.payments.cqrs.command.model.Payment;
import com.payments.cqrs.command.model.PaymentEvent;
import com.payments.cqrs.command.repository.OutboxRepository;
import com.payments.cqrs.command.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-23T16:00:00Z");

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private OutboxRepository outboxRepository;

    private PaymentCommandService service;

    @BeforeEach
    void setUp() {
        service = new PaymentCommandService(
                paymentRepository,
                outboxRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void authorizesAndEnqueuesOneOutboxEvent() {
        final AuthorizePaymentRequest request = authorizeRequest(12_500);
        when(paymentRepository.findByIdempotencyKey(request.idempotencyKey()))
                .thenReturn(Optional.empty());
        when(paymentRepository.insertIfAbsent(any(Payment.class))).thenReturn(true);

        final PaymentCommandResponse response = service.authorize(request);

        assertThat(response.version()).isEqualTo(1);
        verify(paymentRepository).insertIfAbsent(any(Payment.class));
        verify(outboxRepository).enqueue(any(PaymentEvent.class));
    }

    @Test
    void matchingIdempotencyReplayDoesNotWriteOrEnqueue() {
        final AuthorizePaymentRequest request = authorizeRequest(12_500);
        final Payment existing = authorized(12_500);
        when(paymentRepository.findByIdempotencyKey(request.idempotencyKey()))
                .thenReturn(Optional.of(existing));

        final PaymentCommandResponse response = service.authorize(request);

        assertThat(response.paymentId()).isEqualTo(existing.id());
        assertThat(response.version()).isEqualTo(existing.version());
        verify(paymentRepository, never()).insertIfAbsent(any());
        verify(outboxRepository, never()).enqueue(any());
    }

    @Test
    void conflictingIdempotencyPayloadIsRejectedWithoutWrites() {
        final AuthorizePaymentRequest request = authorizeRequest(15_000);
        when(paymentRepository.findByIdempotencyKey(request.idempotencyKey()))
                .thenReturn(Optional.of(authorized(12_500)));

        assertThatThrownBy(() -> service.authorize(request))
                .isInstanceOf(IdempotencyConflictException.class);

        verify(paymentRepository, never()).insertIfAbsent(any());
        verify(outboxRepository, never()).enqueue(any());
    }

    @Test
    void staleVersionIsRejectedBeforeCommandPersistence() {
        final Payment current = authorized(12_500);
        when(paymentRepository.findById(current.id())).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> service.capture(
                current.id(),
                new com.payments.cqrs.command.dto.VersionedPaymentCommand(2)))
                .isInstanceOf(OptimisticConcurrencyException.class);

        verify(paymentRepository, never()).updateAtVersion(any(), any(Long.class));
        verify(outboxRepository, never()).enqueue(any());
    }

    private AuthorizePaymentRequest authorizeRequest(long amountCents) {
        return new AuthorizePaymentRequest(
                "merchant-42",
                "order-1001",
                amountCents,
                "USD",
                "merchant-42:order-1001");
    }

    private Payment authorized(long amountCents) {
        return Payment.authorize(
                "merchant-42",
                "order-1001",
                "merchant-42:order-1001",
                amountCents,
                "USD",
                NOW);
    }
}
