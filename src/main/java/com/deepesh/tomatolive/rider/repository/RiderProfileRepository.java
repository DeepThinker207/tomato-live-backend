package com.deepesh.tomatolive.rider.repository;

import com.deepesh.tomatolive.rider.entity.RiderProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RiderProfileRepository extends JpaRepository<RiderProfile, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RiderProfile p where p.userId = :id")
    Optional<RiderProfile> findByIdForUpdate(@Param("id") UUID id);

    // Two workers may rank the same profiles in opposite distance order.
    @Query(value = """
            SELECT * FROM rider_profiles WHERE user_id = :id
            AND active_order_count + reserved_offer_count < capacity
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<RiderProfile> tryLockAvailable(@Param("id") UUID id);
}
