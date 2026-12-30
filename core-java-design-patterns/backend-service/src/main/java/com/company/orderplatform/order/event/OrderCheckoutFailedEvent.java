package com.company.orderplatform.order.event;

/**
 * Event published after checkout compensation.
 *
 * @param orderId restored order identifier
 * @param reason safe failure description
 */
public record OrderCheckoutFailedEvent(String orderId, String reason) {
}
