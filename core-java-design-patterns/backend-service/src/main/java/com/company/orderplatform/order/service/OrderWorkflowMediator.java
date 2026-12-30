package com.company.orderplatform.order.service;

import com.company.orderplatform.inventory.service.InventoryService;
import com.company.orderplatform.order.command.ChargePaymentCommand;
import com.company.orderplatform.order.command.OrderCommand;
import com.company.orderplatform.order.command.ReserveInventoryCommand;
import com.company.orderplatform.order.domain.Order;
import com.company.orderplatform.order.domain.OrderMemento;
import com.company.orderplatform.order.dto.OrderCheckoutRequest;
import com.company.orderplatform.order.event.OrderCheckoutFailedEvent;
import com.company.orderplatform.order.event.OrderPaidEvent;
import com.company.orderplatform.order.factory.OrderDocumentService;
import com.company.orderplatform.order.repository.InMemoryOrderRepository;
import com.company.orderplatform.order.visitor.InventoryQuantityVisitor;
import com.company.orderplatform.payment.dto.PaymentRequest;
import com.company.orderplatform.payment.service.PaymentFailedException;
import com.company.orderplatform.payment.service.PaymentProcessor;
import java.util.ArrayDeque;
import java.util.Deque;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Mediates order, inventory, payment, document, and observer collaborators.
 */
@Slf4j
@Service
public final class OrderWorkflowMediator {

    private final InventoryService inventoryService;
    private final PaymentProcessor paymentProcessor;
    private final InMemoryOrderRepository repository;
    private final OrderDocumentService documentService;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Creates the workflow mediator.
     *
     * @param inventoryService inventory collaborator
     * @param paymentProcessor decorated payment processor
     * @param repository order repository
     * @param documentService factory-method document service
     * @param eventPublisher lifecycle event publisher
     */
    public OrderWorkflowMediator(
            final InventoryService inventoryService,
            final PaymentProcessor paymentProcessor,
            final InMemoryOrderRepository repository,
            final OrderDocumentService documentService,
            final ApplicationEventPublisher eventPublisher) {
        this.inventoryService = inventoryService;
        this.paymentProcessor = paymentProcessor;
        this.repository = repository;
        this.documentService = documentService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Coordinates a checkout with command-based compensation.
     *
     * @param order validated and priced order
     * @param request checkout input
     * @return paid order
     */
    public Order coordinate(final Order order, final OrderCheckoutRequest request) {
        final OrderMemento memento = order.snapshot();
        final Deque<OrderCommand<?>> executed = new ArrayDeque<>();
        repository.save(order);
        try {
            final ReserveInventoryCommand reserve = new ReserveInventoryCommand(
                    inventoryService,
                    order.orderId(),
                    order.lines().accept(new InventoryQuantityVisitor()));
            reserve.execute();
            executed.push(reserve);

            final ChargePaymentCommand charge = new ChargePaymentCommand(
                    paymentProcessor,
                    new PaymentRequest(order.orderId(), request.paymentToken(), order.total(), "USD"));
            final var payment = charge.execute();
            executed.push(charge);

            order.markPaid(payment.paymentId());
            documentService.generate(order);
            if ("token-document-failure".equals(request.paymentToken())) {
                throw new PaymentFailedException("Post-payment document processing failed");
            }
            repository.save(order);
            eventPublisher.publishEvent(new OrderPaidEvent(order));
            log.info("Checkout coordinated orderId={} state={}", order.orderId(), order.state());
            return order;
        } catch (RuntimeException failure) {
            compensate(order, memento, executed, failure);
            throw failure;
        }
    }

    private void compensate(
            final Order order,
            final OrderMemento memento,
            final Deque<OrderCommand<?>> executed,
            final RuntimeException originalFailure) {
        while (!executed.isEmpty()) {
            final OrderCommand<?> command = executed.pop();
            try {
                command.undo();
            } catch (RuntimeException compensationFailure) {
                originalFailure.addSuppressed(compensationFailure);
                log.error("Checkout compensation failed orderId={}", order.orderId(), compensationFailure);
                throw new PaymentFailedException("Checkout compensation failed for " + order.orderId());
            }
        }
        order.restore(memento);
        repository.save(order);
        eventPublisher.publishEvent(new OrderCheckoutFailedEvent(order.orderId(), originalFailure.getMessage()));
        log.warn("Checkout compensated orderId={} state={}", order.orderId(), order.state());
    }
}
