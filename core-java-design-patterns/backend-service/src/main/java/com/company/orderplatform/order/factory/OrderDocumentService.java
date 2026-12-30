package com.company.orderplatform.order.factory;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.exception.OrderValidationException;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Selects the factory method appropriate to the current order state.
 */
@Service
public final class OrderDocumentService {

    private final List<DocumentGeneratorFactory> factories;

    /**
     * Creates the document service.
     *
     * @param factories registered factories
     */
    public OrderDocumentService(final List<DocumentGeneratorFactory> factories) {
        this.factories = List.copyOf(factories);
    }

    /**
     * Generates a state-specific document.
     *
     * @param order order aggregate
     * @return generated document
     */
    public GeneratedDocument generate(final Order order) {
        return factories.stream()
                .filter(factory -> factory.supportedState() == order.state())
                .findFirst()
                .orElseThrow(() -> new OrderValidationException(
                        "No document generator for state " + order.state()))
                .create(order);
    }
}
