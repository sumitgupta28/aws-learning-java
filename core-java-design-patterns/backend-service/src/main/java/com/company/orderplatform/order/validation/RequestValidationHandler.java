package com.company.orderplatform.order.validation;

import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderLineRequest;
import com.company.orderplatform.order.exception.OrderValidationException;
import org.springframework.stereotype.Component;

/**
 * Validates request shape and recursive item/bundle rules.
 */
@Component
public final class RequestValidationHandler extends OrderValidationHandler {

    @Override
    protected void doValidate(final OrderCheckoutRequest request) {
        request.lines().forEach(this::validateLine);
    }

    private void validateLine(final OrderLineRequest line) {
        switch (line.type()) {
            case "ITEM" -> {
                if (line.productId() == null || line.productId().isBlank()
                        || line.quantity() == null || line.quantity() <= 0) {
                    throw new OrderValidationException("Item requires a product and positive quantity");
                }
            }
            case "BUNDLE" -> {
                if (line.name() == null || line.name().isBlank() || line.children().isEmpty()) {
                    throw new OrderValidationException("Bundle requires a name and at least one child");
                }
                line.children().forEach(this::validateLine);
            }
            default -> throw new OrderValidationException("Unsupported order line type: " + line.type());
        }
    }
}
