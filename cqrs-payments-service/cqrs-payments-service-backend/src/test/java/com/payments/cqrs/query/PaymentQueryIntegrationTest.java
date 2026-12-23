package com.payments.cqrs.query;

import com.payments.cqrs.IntegrationTestBase;
import com.payments.cqrs.query.dto.PaymentPageResponse;
import com.payments.cqrs.query.service.PaymentQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentQueryIntegrationTest extends IntegrationTestBase {

    @Autowired
    private PaymentQueryService queryService;

    @Test
    void merchantPaginationUsesStableKeysetOrderWithoutDuplicates() {
        insertProjection(
                UUID.randomUUID(),
                "order-page-1",
                Instant.parse("2026-12-23T16:00:03Z"));
        insertProjection(
                UUID.randomUUID(),
                "order-page-2",
                Instant.parse("2026-12-23T16:00:02Z"));
        insertProjection(
                UUID.randomUUID(),
                "order-page-3",
                Instant.parse("2026-12-23T16:00:01Z"));

        final PaymentPageResponse first = queryService.findByMerchant(
                "merchant-page",
                2,
                null);
        final PaymentPageResponse second = queryService.findByMerchant(
                "merchant-page",
                2,
                first.nextCursor());

        assertThat(first.items()).hasSize(2);
        assertThat(first.hasNextPage()).isTrue();
        assertThat(first.nextCursor()).isNotBlank();
        assertThat(second.items()).hasSize(1);
        assertThat(second.hasNextPage()).isFalse();
        assertThat(second.nextCursor()).isNull();
        assertThat(first.items().getFirst().orderId()).isEqualTo("order-page-1");
        assertThat(second.items().getFirst().orderId()).isEqualTo("order-page-3");
    }

    private void insertProjection(UUID paymentId, String orderId, Instant createdAt) {
        jdbcTemplate.update("""
                        INSERT INTO read_model.payment_summary_view (
                            payment_id, merchant_id, order_id, amount_cents,
                            captured_cents, refunded_cents, net_settled_cents,
                            currency, status, last_event_type, last_version,
                            created_at, updated_at, projected_at
                        )
                        VALUES (?, 'merchant-page', ?, 12500, 12500, 0, 12500,
                                'USD', 'CAPTURED', 'PaymentCaptured', 2, ?, ?, ?)
                        """,
                paymentId,
                orderId,
                java.sql.Timestamp.from(createdAt),
                java.sql.Timestamp.from(createdAt),
                java.sql.Timestamp.from(createdAt));
    }
}
