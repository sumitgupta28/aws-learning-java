package com.example.search.product.controller;

import com.example.search.product.dto.SearchResponse;
import com.example.search.product.service.ProductSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for product search. */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductSearchService service;

    /**
     * Creates the controller.
     *
     * @param service search service
     */
    public ProductController(final ProductSearchService service) {
        this.service = service;
    }

    /**
     * Searches products with optional filters.
     *
     * @param q          full-text query
     * @param categoryId exact category match
     * @param minPrice   minimum price
     * @param maxPrice   maximum price
     * @param tags       tags that must all be present
     * @param color      attribute color filter
     * @param attributes JSON object the attributes must contain
     * @param sort       relevance, price_asc or price_desc
     * @return matching products
     */
    @Operation(summary = "Search products", description = "Dynamic full-text, tag, attribute and price search")
    @ApiResponse(responseCode = "200", description = "Search results")
    @ApiResponse(responseCode = "400", description = "Invalid parameter")
    @GetMapping("/search")
    public SearchResponse search(
            @RequestParam(required = false) final String q,
            @RequestParam(required = false) final Integer categoryId,
            @RequestParam(required = false) final BigDecimal minPrice,
            @RequestParam(required = false) final BigDecimal maxPrice,
            @RequestParam(required = false) final List<String> tags,
            @RequestParam(required = false) final String color,
            @RequestParam(required = false) final String attributes,
            @RequestParam(required = false) final String sort) {
        return service.search(q, categoryId, minPrice, maxPrice, tags, color, attributes, sort);
    }
}
