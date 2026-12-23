package com.payments.cqrs.command;

import com.payments.cqrs.IntegrationTestBase;
import com.payments.cqrs.command.dto.AuthorizePaymentRequest;
import com.payments.cqrs.command.dto.PaymentCommandResponse;
import com.payments.cqrs.command.exceptions.IdempotencyConflictException;
import com.payments.cqrs.command.service.PaymentCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentCommandIntegrationTest extends IntegrationTestBase {

    @Autowired
    private PaymentCommandService commandService;

    @Test
    void idempotentAuthorizationCreatesOnlyOnePaymentAndOutboxEvent() {
        final AuthorizePaymentRequest request = authorizeRequest("idempotent-order", 12_500);

        final PaymentCommandResponse first = commandService.authorize(request);
        final PaymentCommandResponse second = commandService.authorize(request);

        assertThat(second.paymentId()).isEqualTo(first.paymentId());
        assertThat(second.version()).isEqualTo(first.version());
        assertThat(count("write_model.payments")).isOne();
        assertThat(count("write_model.outbox_events")).isOne();
    }

    @Test
    void reusedIdempotencyKeyWithDifferentPayloadConflicts() {
        commandService.authorize(authorizeRequest("conflict-order", 12_500));

        assertThatThrownBy(() -> commandService.authorize(
                authorizeRequest("conflict-order", 15_000)))
                .isInstanceOf(IdempotencyConflictException.class);

        assertThat(count("write_model.payments")).isOne();
        assertThat(count("write_model.outbox_events")).isOne();
    }

    @Test
    void paymentInsertRollsBackWhenOutboxInsertFails() {
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION public.reject_test_outbox_insert()
                RETURNS TRIGGER
                LANGUAGE plpgsql
                AS $$
                BEGIN
                    RAISE EXCEPTION 'simulated outbox persistence failure';
                END;
                $$
                """);
        jdbcTemplate.execute("""
                CREATE TRIGGER reject_outbox_insert
                BEFORE INSERT ON write_model.outbox_events
                FOR EACH ROW EXECUTE FUNCTION public.reject_test_outbox_insert()
                """);

        assertThatThrownBy(() -> commandService.authorize(
                authorizeRequest("atomic-order", 12_500)))
                .isInstanceOf(DataAccessException.class);

        jdbcTemplate.execute("DROP TRIGGER reject_outbox_insert ON write_model.outbox_events");
        assertThat(count("write_model.payments")).isZero();
        assertThat(count("write_model.outbox_events")).isZero();
    }

    private AuthorizePaymentRequest authorizeRequest(String orderId, long amountCents) {
        return new AuthorizePaymentRequest(
                "merchant-integration",
                orderId,
                amountCents,
                "USD",
                "integration:" + orderId);
    }

    private long count(String table) {
        final Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Long.class);
        return count == null ? 0 : count;
    }
}
