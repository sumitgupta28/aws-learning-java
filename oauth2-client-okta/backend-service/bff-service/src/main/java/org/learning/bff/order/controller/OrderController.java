package org.learning.bff.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.learning.bff.order.dto.CreateOrderRequest;
import org.learning.bff.order.dto.OrderResponse;
import org.learning.bff.order.service.OrderProxyService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the cookie-authenticated BFF order API. */
@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders")
public class OrderController {

  private final OrderProxyService orderProxyService;

  /**
   * Creates the controller.
   *
   * @param orderProxyService order proxy
   */
  public OrderController(final OrderProxyService orderProxyService) {
    this.orderProxyService = orderProxyService;
  }

  /**
   * Creates an order through the resource server.
   *
   * @param request validated request
   * @return created order
   */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create an order")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Order created"),
    @ApiResponse(responseCode = "400", description = "Invalid request"),
    @ApiResponse(responseCode = "401", description = "Authentication required")
  })
  public OrderResponse create(@Valid @RequestBody final CreateOrderRequest request) {
    return orderProxyService.create(request);
  }

  /**
   * Lists orders for the authenticated principal.
   *
   * @return owner-scoped orders
   */
  @GetMapping
  @Operation(summary = "List authenticated user's orders")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Orders returned"),
    @ApiResponse(responseCode = "401", description = "Authentication required")
  })
  public List<OrderResponse> list() {
    return orderProxyService.list();
  }
}
