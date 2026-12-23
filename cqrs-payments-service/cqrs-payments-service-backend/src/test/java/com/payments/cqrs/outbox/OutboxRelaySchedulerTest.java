package com.payments.cqrs.outbox;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelaySchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-23T16:00:00Z");

    @Mock
    private OutboxRelayRepository repository;

    @Mock
    private OutboxProjectionDispatcher dispatcher;

    @Test
    void projectsAndPublishesClaimedRows() {
        final OutboxEventRow row = row(0);
        final OutboxRelayScheduler scheduler = scheduler(5);
        when(repository.claimDue(NOW, 20)).thenReturn(List.of(row));
        when(dispatcher.dispatch(row, NOW))
                .thenReturn(true);

        assertThat(scheduler.relayBatch()).isEqualTo(1);

        verify(repository, never()).markFailed(any(), anyInt(), any(), any());
        verify(dispatcher).dispatch(row, NOW);
    }

    @Test
    void retriesFailedProjectionWithBackoff() {
        final OutboxEventRow row = row(0);
        final OutboxRelayScheduler scheduler = scheduler(5);
        when(repository.claimDue(NOW, 20)).thenReturn(List.of(row));
        when(dispatcher.dispatch(any(), eq(NOW)))
                .thenThrow(new IllegalArgumentException("bad payload"));

        assertThat(scheduler.relayBatch()).isEqualTo(1);

        verify(repository).markFailed(
                row.id(),
                1,
                OutboxStatus.PENDING,
                NOW.plusSeconds(1));
    }

    @Test
    void deadLettersRowAtMaximumRetries() {
        final OutboxEventRow row = row(1);
        final OutboxRelayScheduler scheduler = scheduler(2);
        when(repository.claimDue(NOW, 20)).thenReturn(List.of(row));
        when(dispatcher.dispatch(any(), eq(NOW)))
                .thenThrow(new IllegalArgumentException("bad payload"));

        scheduler.relayBatch();

        verify(repository).markFailed(
                row.id(),
                2,
                OutboxStatus.DEAD_LETTER,
                NOW);
    }

    private OutboxRelayScheduler scheduler(int maxRetries) {
        return new OutboxRelayScheduler(
                repository,
                dispatcher,
                Clock.fixed(NOW, ZoneOffset.UTC),
                true,
                20,
                maxRetries,
                Duration.ofSeconds(1),
                Duration.ofMinutes(1));
    }

    private OutboxEventRow row(int retryCount) {
        return new OutboxEventRow(
                UUID.randomUUID(),
                "Payment",
                UUID.randomUUID(),
                "PaymentCaptured",
                2,
                "{\"payment\":{}}",
                retryCount,
                NOW.minusSeconds(5));
    }
}
