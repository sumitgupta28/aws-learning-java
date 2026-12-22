package com.example.highavailabilityecommerce.product.controller;

import com.example.highavailabilityecommerce.product.dto.ProductResponse;
import com.example.highavailabilityecommerce.product.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes product catalog endpoints.
 */
@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService productService;

    /**
     * Creates the product controller.
     *
     * @param productService product service
     */
    public ProductController(final ProductService productService) {
        this.productService = productService;
    }

    /**
     * Lists all products.
     *
     * @return product catalog
     */
    @GetMapping
    @Operation(summary = "List products")
    @ApiResponse(responseCode = "200", description = "Products returned")
    public List<ProductResponse> listProducts() {
        return productService.listProducts();
    }

    /**
     * Gets a product by identifier.
     *
     * @param productId product identifier
     * @return matching product
     */
    @GetMapping("/{productId}")
    @Operation(summary = "Get a product")
    @ApiResponse(responseCode = "200", description = "Product returned")
    @ApiResponse(responseCode = "404", description = "Product not found")
    public ProductResponse getProduct(@PathVariable final UUID productId) {
        return productService.getProduct(productId);
    }
}

