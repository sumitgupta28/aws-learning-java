package com.example.quickbite.restaurant.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Restaurant returned by the API.
 *
 * @param id             restaurant id
 * @param name           name
 * @param cuisine        cuisine
 * @param tags           tags
 * @param rating         average rating
 * @param longitude      longitude
 * @param latitude       latitude
 * @param distanceMeters distance from the search point, null when not a nearby search
 */
@Schema(description = "A restaurant")
public record RestaurantResponse(
        String id,
        String name,
        String cuisine,
        List<String> tags,
        Double rating,
        double longitude,
        double latitude,
        @Schema(description = "Distance from the search point in meters; null for the plain list")
        Double distanceMeters) {
}
