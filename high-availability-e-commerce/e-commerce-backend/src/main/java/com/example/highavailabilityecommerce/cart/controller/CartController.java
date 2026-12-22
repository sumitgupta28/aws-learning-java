package com.example.highavailabilityecommerce.cart.controller;

import com.example.highavailabilityecommerce.cart.dto.AddCartItemRequest;
import com.example.highavailabilityecommerce.cart.dto.CartResponse;
import com.example.highavailabilityecommerce.cart.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes shopping-cart endpoints.
 */
@RestController
@RequestMapping("/api/v1/carts")
public class CartController {

    private final CartService cartService;

    /**
     * Creates the cart controller.
     *
     * @param cartService cart service
     */
    public CartController(final CartService cartService) {
        this.cartService = cartService;
    }

    /**
     * Creates an empty cart.
     *
     * @return created cart
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a cart")
    @ApiResponse(responseCode = "201", description = "Cart created")
    public CartResponse createCart() {
        return cartService.createCart();
    }

    /**
     * Gets a cart.
     *
     * @param cartId cart identifier
     * @return cart state
     */
    @GetMapping("/{cartId}")
    @Operation(summary = "Get a cart")
    @ApiResponse(responseCode = "200", description = "Cart returned")
    @ApiResponse(responseCode = "404", description = "Cart not found")
    public CartResponse getCart(@PathVariable final String cartId) {
        return cartService.getCart(cartId);
    }

    /**
     * Adds or replaces an item.
     *
     * @param cartId cart identifier
     * @param request item details
     * @return updated cart
     */
    @PutMapping("/{cartId}/items")
    @Operation(summary = "Add or replace a cart item")
    @ApiResponse(responseCode = "200", description = "Cart updated")
    public CartResponse addItem(
            @PathVariable final String cartId,
            @Valid @RequestBody final AddCartItemRequest request
    ) {
        return cartService.addItem(cartId, request);
    }

    /**
     * Removes a cart item.
     *
     * @param cartId cart identifier
     * @param productId product identifier
     * @return updated cart
     */
    @DeleteMapping("/{cartId}/items/{productId}")
    @Operation(summary = "Remove a cart item")
    @ApiResponse(responseCode = "200", description = "Cart item removed")
    public CartResponse removeItem(
            @PathVariable final String cartId,
            @PathVariable final UUID productId
    ) {
        return cartService.removeItem(cartId, productId);
    }
}

