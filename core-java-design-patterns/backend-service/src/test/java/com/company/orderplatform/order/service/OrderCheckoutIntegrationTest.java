package com.company.orderplatform.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.orderplatform.inventory.service.InventoryService;
import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderState;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderLineRequest;
import com.company.orderplatform.order.dto.OrderResponse;
import com.company.orderplatform.order.repository.InMemoryOrderRepository;
import com.company.orderplatform.payment.service.PaymentFailedException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class OrderCheckoutIntegrationTest {

    @Autowired
    private OrderCheckoutFacade facade;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InMemoryOrderRepository repository;

    @Test
    void checksOutNestedBundleAndReplaysIdempotently() {
        final int booksBefore = inventoryService.available("SKU-BOOK");
        final int keyboardsBefore = inventoryService.available("SKU-KEYBOARD");
        final OrderCheckoutRequest request = request(
                "multi-item-" + UUID.randomUUID(),
                "token-approved",
                List.of(
                        item("SKU-BOOK", 2),
                        bundle("Desk set", item("SKU-KEYBOARD", 1))));

        final OrderResponse response = facade.checkout(request);
        final OrderResponse replay = facade.checkout(request);

        assertThat(response.state()).isEqualTo("PAID");
        assertThat(response.items()).hasSize(2);
        assertThat(response.subtotal()).isEqualByComparingTo("128.98");
        assertThat(response.discount()).isEqualByComparingTo("12.90");
        assertThat(response.tax()).isEqualByComparingTo("9.29");
        assertThat(response.total()).isEqualByComparingTo("125.37");
        assertThat(replay).isEqualTo(response);
        assertThat(inventoryService.available("SKU-BOOK")).isEqualTo(booksBefore - 2);
        assertThat(inventoryService.available("SKU-KEYBOARD")).isEqualTo(keyboardsBefore - 1);
    }

    @Test
    void releasesInventoryAndRestoresMementoWhenPaymentFails() {
        final String key = "declined-" + UUID.randomUUID();
        final int booksBefore = inventoryService.available("SKU-BOOK");

        assertThatThrownBy(() -> facade.checkout(request(key, "token-declined", List.of(item("SKU-BOOK", 1)))))
                .isInstanceOf(PaymentFailedException.class);

        final Order restored = repository.findByIdempotencyKey(key).orElseThrow();
        assertThat(restored.state()).isEqualTo(OrderState.PENDING);
        assertThat(restored.paymentId()).isNull();
        assertThat(inventoryService.available("SKU-BOOK")).isEqualTo(booksBefore);
    }

    @Test
    void refundsPaymentAndReleasesInventoryAfterPostPaymentFailure() {
        final String key = "document-failure-" + UUID.randomUUID();
        final int miceBefore = inventoryService.available("SKU-MOUSE");

        assertThatThrownBy(() -> facade.checkout(
                request(key, "token-document-failure", List.of(item("SKU-MOUSE", 3)))))
                .isInstanceOf(PaymentFailedException.class)
                .hasMessageContaining("Post-payment");

        final Order restored = repository.findByIdempotencyKey(key).orElseThrow();
        assertThat(restored.state()).isEqualTo(OrderState.PENDING);
        assertThat(restored.paymentId()).isNull();
        assertThat(inventoryService.available("SKU-MOUSE")).isEqualTo(miceBefore);
    }

    @Test
    void retriesTransientPaymentAndCompletesCheckout() {
        final OrderResponse response = facade.checkout(request(
                "transient-" + UUID.randomUUID(),
                "token-transient",
                List.of(item("SKU-LAMP", 1))));

        assertThat(response.state()).isEqualTo("PAID");
        assertThat(response.total()).isGreaterThan(BigDecimal.ZERO);
    }

    private OrderCheckoutRequest request(
            final String idempotencyKey,
            final String paymentToken,
            final List<OrderLineRequest> lines) {
        return new OrderCheckoutRequest(
                idempotencyKey,
                "customer-demo",
                "US",
                paymentToken,
                "VIP",
                "VIP AND SUBTOTAL_GE 100",
                lines);
    }

    private OrderLineRequest item(final String productId, final int quantity) {
        return new OrderLineRequest("ITEM", productId, quantity, null, List.of());
    }

    private OrderLineRequest bundle(final String name, final OrderLineRequest... children) {
        return new OrderLineRequest("BUNDLE", null, null, name, List.of(children));
    }
}
