package com.example.quickbite.restaurant.repository;

import com.example.quickbite.restaurant.domain.Restaurant;
import java.util.List;

/** Geospatial query contract for restaurants. */
public interface RestaurantRepositoryCustom {

    /**
     * Finds restaurants within a radius, nearest first, optionally filtered by tag.
     *
     * @param longitude         centre longitude
     * @param latitude          centre latitude
     * @param maxDistanceMeters search radius in meters
     * @param tag               optional tag the restaurant must have; null or blank means any
     * @return matching restaurants ordered by distance
     */
    List<Restaurant> findNearby(double longitude, double latitude, double maxDistanceMeters, String tag);
}
