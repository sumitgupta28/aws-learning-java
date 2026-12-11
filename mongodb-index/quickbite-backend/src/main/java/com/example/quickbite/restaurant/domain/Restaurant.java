package com.example.quickbite.restaurant.domain;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A restaurant. {@code location} has a 2dsphere index for {@code $near} queries, and
 * {@code tags_rating_idx} is a multikey + sort index for tag filtering ordered by rating.
 */
@Document(collection = "restaurants")
@CompoundIndex(name = "tags_rating_idx", def = "{'tags': 1, 'rating': -1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Restaurant {

    @Id
    private String id;

    private String name;

    private String cuisine;

    private List<String> tags;

    private Double rating;

    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint location;
}
