package com.deepesh.tomatolive.restaurant.repository;

import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RestaurantRepository extends JpaRepository<Restaurant, UUID> {

    boolean existsByIdAndActiveTrue(UUID id);
}
