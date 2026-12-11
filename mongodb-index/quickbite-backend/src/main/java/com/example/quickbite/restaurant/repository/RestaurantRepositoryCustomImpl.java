package com.example.quickbite.restaurant.repository;

import com.example.quickbite.restaurant.domain.Restaurant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** {@code $near} implementation backed by the 2dsphere index on {@code location}. */
@RequiredArgsConstructor
public class RestaurantRepositoryCustomImpl implements RestaurantRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    @Override
    public List<Restaurant> findNearby(final double longitude, final double latitude,
                                       final double maxDistanceMeters, final String tag) {
        final GeoJsonPoint centre = new GeoJsonPoint(longitude, latitude);
        final Query query = new Query(Criteria.where("location").near(centre).maxDistance(maxDistanceMeters));
        if (tag != null && !tag.isBlank()) {
            query.addCriteria(Criteria.where("tags").is(tag.trim().toLowerCase()));
        }
        return mongoTemplate.find(query, Restaurant.class);
    }
}
