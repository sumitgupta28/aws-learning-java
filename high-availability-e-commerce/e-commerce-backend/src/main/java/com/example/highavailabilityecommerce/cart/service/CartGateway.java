package com.example.highavailabilityecommerce.cart.service;

import com.example.highavailabilityecommerce.cart.dto.CartResponse;

/**
 * Stable feature boundary for shopping-cart operations used by other features.
 */
public interface CartGateway {

    /**
     * Gets a cart.
     *
     * @param cartId cart identifier
     * @return cart state
     */
    CartResponse getCart(String cartId);

    /**
     * Deletes a completed cart.
     *
     * @param cartId cart identifier
     */
    void deleteCart(String cartId);
}

