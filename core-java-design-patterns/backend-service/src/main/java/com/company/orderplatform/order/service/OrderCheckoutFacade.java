package com.company.orderplatform.order.service;

import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.dto.OrderResponse;
import com.company.orderplatform.order.exception.OrderNotFoundException;
import com.company.orderplatform.order.mapper.OrderMapper;
import com.company.orderplatform.order.repository.InMemoryOrderRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Facade providing the single application entry point for checkout and lookup.
 */
@Slf4j
@Service
public final class OrderCheckoutFacade {

    private final StandardCheckoutWorkflow workflow;
    private final InMemoryOrderRepository repository;
    private final OrderMapper mapper;

    /**
     * Creates the checkout facade.
     *
     * @param workflow checkout workflow
     * @param repository order repository
     * @param mapper API mapper
     */
    public OrderCheckoutFacade(
            final StandardCheckoutWorkflow workflow,
            final InMemoryOrderRepository repository,
            final OrderMapper mapper) {
        this.workflow = workflow;
        this.repository = repository;
        this.mapper = mapper;
    }

    /**
     * Executes or replays an idempotent checkout.
     *
     * @param request checkout request
     * @return created or replayed response
     */
    public synchronized OrderResponse checkout(final OrderCheckoutRequest request) {
        final Order order = repository.findByIdempotencyKey(request.idempotencyKey())
                .filter(existing -> existing.state() == com.company.orderplatform.order.domain.OrderState.PAID)
                .orElseGet(() -> {
                    log.info("Checkout started idempotencyKey={}", request.idempotencyKey());
                    return workflow.execute(request);
                });
        return mapper.toResponse(order);
    }

    /**
     * Retrieves an order by identifier.
     *
     * @param orderId order identifier
     * @return order response
     */
    public OrderResponse findById(final String orderId) {
        return repository.findById(orderId)
                .map(mapper::toResponse)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }
}
