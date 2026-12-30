package com.company.orderplatform.order.event;

import com.company.orderplatform.payment.adapter.OrderErpPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Observer listeners for paid and failed order lifecycle events.
 */
@Slf4j
@Component
public final class OrderLifecycleListeners {

    private final OrderErpPublisher erpPublisher;
    private final OrderNotification notification;

    /**
     * Creates lifecycle observers.
     *
     * @param erpPublisher ERP adapter
     * @param notification bridged notification
     */
    public OrderLifecycleListeners(
            final OrderErpPublisher erpPublisher,
            final OrderNotification notification) {
        this.erpPublisher = erpPublisher;
        this.notification = notification;
    }

    /**
     * Synchronizes the paid order through the adapter.
     *
     * @param event paid event
     */
    @EventListener
    public void synchronizeErp(final OrderPaidEvent event) {
        erpPublisher.publish(event.order());
    }

    /**
     * Delivers a paid-order notification.
     *
     * @param event paid event
     */
    @EventListener
    public void notifyCustomer(final OrderPaidEvent event) {
        notification.send(event.order());
    }

    /**
     * Records analytics for the successful checkout.
     *
     * @param event paid event
     */
    @EventListener
    public void recordAnalytics(final OrderPaidEvent event) {
        log.info("Checkout analytics state=paid orderId={} total={}", event.order().orderId(), event.order().total());
    }

    /**
     * Records a compensated checkout.
     *
     * @param event failed checkout event
     */
    @EventListener
    public void recordFailure(final OrderCheckoutFailedEvent event) {
        log.warn("Checkout analytics state=failed orderId={} reason={}", event.orderId(), event.reason());
    }
}
