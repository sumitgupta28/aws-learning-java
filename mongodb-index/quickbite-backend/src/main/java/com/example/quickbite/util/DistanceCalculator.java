package com.example.quickbite.util;

import org.springframework.stereotype.Component;

/** Great-circle distance helper. */
@Component
public class DistanceCalculator {

    private static final double EARTH_RADIUS_METERS = 6_371_000d;

    /**
     * Computes the haversine distance between two coordinates.
     *
     * @param lat1 first latitude
     * @param lng1 first longitude
     * @param lat2 second latitude
     * @param lng2 second longitude
     * @return distance in meters
     */
    public double meters(final double lat1, final double lng1, final double lat2, final double lng2) {
        final double dLat = Math.toRadians(lat2 - lat1);
        final double dLng = Math.toRadians(lng2 - lng1);
        final double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(a));
    }
}
