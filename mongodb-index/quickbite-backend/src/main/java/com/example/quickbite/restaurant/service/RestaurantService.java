package com.example.quickbite.restaurant.service;

import com.example.quickbite.restaurant.domain.Restaurant;
import com.example.quickbite.restaurant.dto.RestaurantResponse;
import com.example.quickbite.restaurant.repository.RestaurantRepository;
import com.example.quickbite.util.DistanceCalculator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Restaurant listing and nearby search. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RestaurantService {

    private final RestaurantRepository repository;
    private final DistanceCalculator distanceCalculator;

    /**
     * Lists every restaurant.
     *
     * @return all restaurants
     */
    public List<RestaurantResponse> findAll() {
        return repository.findAll().stream().map(r -> toResponse(r, null)).toList();
    }

    /**
     * Finds restaurants near a point, nearest first.
     *
     * @param lng               centre longitude
     * @param lat               centre latitude
     * @param maxDistanceMeters radius in meters
     * @param tag               optional tag filter
     * @return restaurants with their distance from the point
     * @throws IllegalArgumentException when coordinates or radius are out of range
     */
    public List<RestaurantResponse> findNearby(final double lng, final double lat,
                                               final double maxDistanceMeters, final String tag) {
        if (lng < -180 || lng > 180 || lat < -90 || lat > 90) {
            throw new IllegalArgumentException("Coordinates out of range");
        }
        if (maxDistanceMeters <= 0) {
            throw new IllegalArgumentException("maxDistanceMeters must be positive");
        }
        final List<RestaurantResponse> result = repository.findNearby(lng, lat, maxDistanceMeters, tag).stream()
                .map(r -> toResponse(r, distanceCalculator.meters(lat, lng, r.getLocation().getY(),
                        r.getLocation().getX())))
                .toList();
        log.info("Nearby search (radius={}m, tag={}) returned {} restaurants", maxDistanceMeters, tag, result.size());
        return result;
    }

    private RestaurantResponse toResponse(final Restaurant r, final Double distance) {
        return new RestaurantResponse(r.getId(), r.getName(), r.getCuisine(), r.getTags(), r.getRating(),
                r.getLocation().getX(), r.getLocation().getY(), distance);
    }
}
