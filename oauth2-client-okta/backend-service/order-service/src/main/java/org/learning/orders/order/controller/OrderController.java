package org.learning.orders.order.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.learning.orders.order.dto.CreateOrderRequest;
import org.learning.orders.order.dto.OrderResponse;
import org.learning.orders.order.service.OrderService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the internal JWT-protected order API. */
@RestController
@RequestMapping("/internal/orders")
@Tag(name = "Internal orders")
public class OrderController {

  private final OrderService orderService;

  /**
   * Creates the controller.
   *
   * @param orderService order application service
   */
  public OrderController(final OrderService orderService) {
    this.orderService = orderService;
  }

  /**
   * Creates an order owned by the authenticated JWT subject.
   *
   * @param request validated order request
   * @param jwt validated JWT
   * @return created order
   */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create an order")
  @ApiResponses({
    @ApiResponse(responseCode = "201", description = "Order created"),
    @ApiResponse(responseCode = "400", description = "Invalid request"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
  })
  public OrderResponse create(
      @Valid @RequestBody final CreateOrderRequest request,
      @AuthenticationPrincipal final Jwt jwt) {
    return orderService.create(request, jwt);
  }

  /**
   * Lists orders owned by the authenticated JWT subject.
   *
   * @param jwt validated JWT
   * @return owner-scoped orders
   */
  @GetMapping
  @Operation(summary = "List authenticated user's orders")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Orders returned"),
    @ApiResponse(responseCode = "401", description = "Missing or invalid JWT")
  })
  public List<OrderResponse> list(@AuthenticationPrincipal final Jwt jwt) {
    return orderService.list(jwt);
  }
}
