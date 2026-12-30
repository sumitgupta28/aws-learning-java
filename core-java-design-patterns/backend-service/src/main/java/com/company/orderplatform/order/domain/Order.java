package com.company.orderplatform.order.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Mutable order aggregate whose lifecycle and restoration rules are encapsulated.
 */
public final class Order {

    private final String orderId;
    private final String idempotencyKey;
    private final String customerReference;
    private final String region;
    private final OrderBundle lines;
    private final BigDecimal subtotal;
    private final Instant createdAt;
    private OrderState state;
    private BigDecimal discount;
    private BigDecimal tax;
    private String paymentId;

    Order(
            final String orderId,
            final String idempotencyKey,
            final String customerReference,
            final String region,
            final OrderBundle lines,
            final BigDecimal subtotal,
            final Instant createdAt) {
        this.orderId = Objects.requireNonNull(orderId);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.customerReference = Objects.requireNonNull(customerReference);
        this.region = Objects.requireNonNull(region);
        this.lines = Objects.requireNonNull(lines);
        this.subtotal = Objects.requireNonNull(subtotal);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.state = OrderState.PENDING;
        this.discount = BigDecimal.ZERO;
        this.tax = BigDecimal.ZERO;
    }

    /**
     * Returns the order identifier.
     *
     * @return identifier
     */
    public String orderId() {
        return orderId;
    }

    /**
     * Returns the idempotency key.
     *
     * @return idempotency key
     */
    public String idempotencyKey() {
        return idempotencyKey;
    }

    /**
     * Returns the safe customer reference.
     *
     * @return customer reference
     */
    public String customerReference() {
        return customerReference;
    }

    /**
     * Returns the fulfillment region.
     *
     * @return region
     */
    public String region() {
        return region;
    }

    /**
     * Returns the immutable root composite.
     *
     * @return root bundle
     */
    public OrderBundle lines() {
        return lines;
    }

    /**
     * Returns order creation time.
     *
     * @return creation time
     */
    public Instant createdAt() {
        return createdAt;
    }

    /**
     * Returns the current lifecycle state.
     *
     * @return state
     */
    public OrderState state() {
        return state;
    }

    /**
     * Returns the pre-discount subtotal.
     *
     * @return subtotal
     */
    public BigDecimal subtotal() {
        return subtotal;
    }

    /**
     * Returns the discount amount.
     *
     * @return discount
     */
    public BigDecimal discount() {
        return discount;
    }

    /**
     * Returns the tax amount.
     *
     * @return tax
     */
    public BigDecimal tax() {
        return tax;
    }

    /**
     * Returns the total payable amount.
     *
     * @return total
     */
    public BigDecimal total() {
        return subtotal.subtract(discount).add(tax);
    }

    /**
     * Returns the successful payment identifier.
     *
     * @return payment identifier or {@code null} before payment
     */
    public String paymentId() {
        return paymentId;
    }

    /**
     * Applies monetary calculations.
     *
     * @param calculatedDiscount discount amount
     * @param calculatedTax tax amount
     */
    public synchronized void applyPricing(final BigDecimal calculatedDiscount, final BigDecimal calculatedTax) {
        if (calculatedDiscount.signum() < 0
                || calculatedDiscount.compareTo(subtotal) > 0
                || calculatedTax.signum() < 0) {
            throw new IllegalArgumentException("Invalid order pricing");
        }
        discount = calculatedDiscount;
        tax = calculatedTax;
    }

    /**
     * Marks the order paid and records the payment.
     *
     * @param successfulPaymentId payment identifier
     */
    public synchronized void markPaid(final String successfulPaymentId) {
        state = state.transitionTo(OrderState.PAID);
        paymentId = Objects.requireNonNull(successfulPaymentId);
    }

    /**
     * Marks the order shipped.
     */
    public synchronized void markShipped() {
        state = state.transitionTo(OrderState.SHIPPED);
    }

    /**
     * Cancels the order.
     */
    public synchronized void cancel() {
        state = state.transitionTo(OrderState.CANCELLED);
    }

    /**
     * Captures a snapshot before a potentially failing stage.
     *
     * @return immutable memento
     */
    public synchronized OrderMemento snapshot() {
        return new OrderMemento(state, paymentId, discount, tax, Instant.now());
    }

    /**
     * Restores lifecycle data from a snapshot.
     *
     * @param memento snapshot to restore
     */
    public synchronized void restore(final OrderMemento memento) {
        state = memento.state();
        paymentId = memento.paymentId();
        discount = memento.discount();
        tax = memento.tax();
    }
}
