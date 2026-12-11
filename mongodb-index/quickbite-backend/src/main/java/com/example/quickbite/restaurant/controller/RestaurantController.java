package com.example.quickbite.restaurant.controller;

import com.example.quickbite.restaurant.dto.RestaurantResponse;
import com.example.quickbite.restaurant.service.RestaurantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Restaurant endpoints. */
@RestController
@RequestMapping("/api/restaurants")
@RequiredArgsConstructor
public class RestaurantController {

    private final RestaurantService service;

    /**
     * Lists all restaurants.
     *
     * @return every restaurant
     */
    @Operation(summary = "List all restaurants")
    @ApiResponse(responseCode = "200", description = "All restaurants")
    @GetMapping
    public List<RestaurantResponse> list() {
        return service.findAll();
    }

    /**
     * Finds restaurants near a point using a {@code $near} geospatial query.
     *
     * @param lng               centre longitude
     * @param lat               centre latitude
     * @param maxDistanceMeters radius in meters
     * @param tag               optional tag filter
     * @return nearby restaurants, nearest first
     */
    @Operation(summary = "Find nearby restaurants")
    @ApiResponse(responseCode = "200", description = "Nearby restaurants")
    @ApiResponse(responseCode = "400", description = "Invalid coordinates or radius")
    @GetMapping("/nearby")
    public List<RestaurantResponse> nearby(
            @RequestParam final double lng,
            @RequestParam final double lat,
            @RequestParam(defaultValue = "5000") final double maxDistanceMeters,
            @RequestParam(required = false) final String tag) {
        return service.findNearby(lng, lat, maxDistanceMeters, tag);
    }
}
