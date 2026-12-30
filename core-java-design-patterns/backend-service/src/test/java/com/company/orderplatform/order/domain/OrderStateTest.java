package com.company.orderplatform.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.inventory.flyweight.ProductSpec;
import com.company.orderplatform.order.exception.InvalidOrderStateException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class OrderStateTest {

    @Test
    void permitsSupportedTransitionsAndRejectsTerminalTransition() {
        final Order order = new OrderBuilder(new SnowflakeIdGenerator())
                .idempotencyKey("state-test")
                .customerReference("customer")
                .region("US")
                .addLine(new OrderLineItem(new ProductSpec(
                        "SKU-STATE", "State product", new BigDecimal("10.00"),
                        BigDecimal.ONE, "USD", "TEST"), 1))
                .build();

        order.markPaid("PAY-STATE");
        assertThat(order.state()).isEqualTo(OrderState.PAID);

        order.markShipped();
        assertThat(order.state()).isEqualTo(OrderState.SHIPPED);
        assertThatThrownBy(order::cancel)
                .isInstanceOf(InvalidOrderStateException.class)
                .hasMessageContaining("SHIPPED");
    }
}
