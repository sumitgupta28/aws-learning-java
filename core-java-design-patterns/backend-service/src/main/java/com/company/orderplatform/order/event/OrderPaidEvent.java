package com.company.orderplatform.order.event;

import com.company.orderplatform.order.domain.Order;

/**
 * Event published after a successful checkout.
 *
 * @param order paid order
 */
public record OrderPaidEvent(Order order) {
}
