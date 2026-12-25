package com.deepesh.tomatolive.rider.repository;

import com.deepesh.tomatolive.rider.entity.RiderLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RiderLocationRepository extends JpaRepository<RiderLocation, UUID> {
}
