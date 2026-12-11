package com.example.quickbite.restaurant.repository;

import com.example.quickbite.restaurant.domain.Restaurant;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

/** Repository for {@link Restaurant}, including geospatial search. */
@Repository
public interface RestaurantRepository extends MongoRepository<Restaurant, String>, RestaurantRepositoryCustom {
}
