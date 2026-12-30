package com.company.orderplatform.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.orderplatform.common.SnowflakeIdGenerator;
import com.company.orderplatform.inventory.flyweight.ProductSpec;
import com.company.orderplatform.order.exception.OrderValidationException;
import com.company.orderplatform.order.strategy.PromoRuleInterpreter;
import com.company.orderplatform.order.visitor.FlattenedItemVisitor;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderPatternTest {

    @Test
    void iteratorAndVisitorTraverseNestedCompositeWithoutExposingChildren() {
        final OrderLineItem book = item("SKU-BOOK", "12.00", 2);
        final OrderLineItem mouse = item("SKU-MOUSE", "8.50", 1);
        final OrderBundle root = new OrderBundle("root", List.of(
                book,
                new OrderBundle("nested", List.of(mouse))));

        final List<String> traversed = new ArrayList<>();
        root.iterator().forEachRemaining(component -> traversed.add(
                component instanceof OrderLineItem item ? item.product().productId() : "BUNDLE"));
        assertThat(traversed).containsExactly("BUNDLE", "SKU-BOOK", "BUNDLE", "SKU-MOUSE");
        assertThat(root.accept(new FlattenedItemVisitor()))
                .extracting(item -> item.productId())
                .containsExactly("SKU-BOOK", "SKU-MOUSE");
    }

    @Test
    void prototypeCloneCreatesIndependentOrderIdentity() {
        final OrderTemplate template = new OrderTemplate(
                "starter",
                List.of(new OrderBundle("bundle", List.of(item("SKU-BOOK", "10.00", 1)))));
        final SnowflakeIdGenerator generator = new SnowflakeIdGenerator();

        final Order first = template.cloneOrder(generator, "proto-1", "customer", "US");
        final Order second = template.cloneOrder(generator, "proto-2", "customer", "US");

        assertThat(first.orderId()).isNotEqualTo(second.orderId());
        assertThat(first.lines()).isNotSameAs(second.lines());
        assertThat(first.total()).isEqualByComparingTo(second.total());
    }

    @Test
    void interpreterEvaluatesAndRejectsInvalidExpressions() {
        final PromoRuleInterpreter interpreter = new PromoRuleInterpreter();

        assertThat(interpreter.evaluate(
                "VIP AND SUBTOTAL_GE 100", "VIP", new BigDecimal("125.00"))).isTrue();
        assertThat(interpreter.evaluate(
                "VIP OR SUBTOTAL_GE 100", "STANDARD", new BigDecimal("125.00"))).isTrue();
        assertThatThrownBy(() -> interpreter.evaluate(
                "UNKNOWN", "VIP", BigDecimal.TEN))
                .isInstanceOf(OrderValidationException.class);
    }

    private OrderLineItem item(final String id, final String price, final int quantity) {
        return new OrderLineItem(
                new ProductSpec(id, id, new BigDecimal(price), BigDecimal.ONE, "USD", "TEST"),
                quantity);
    }
}
