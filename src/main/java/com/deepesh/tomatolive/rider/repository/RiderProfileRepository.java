package com.deepesh.tomatolive.rider.repository;

import com.deepesh.tomatolive.rider.entity.RiderProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RiderProfileRepository extends JpaRepository<RiderProfile, UUID> {
}
