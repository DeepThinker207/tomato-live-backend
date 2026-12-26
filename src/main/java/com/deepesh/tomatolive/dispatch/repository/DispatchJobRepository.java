package com.deepesh.tomatolive.dispatch.repository;

import com.deepesh.tomatolive.dispatch.entity.DispatchJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DispatchJobRepository extends JpaRepository<DispatchJob, UUID> {

    Optional<DispatchJob> findByOrder_Id(UUID orderId);

    @Query("select j.order.id from DispatchJob j where j.id = :id")
    Optional<UUID> findOrderId(@Param("id") UUID id);

    @Query(value = "SELECT * FROM dispatch_jobs WHERE id = :id AND status = 'PROCESSING' AND locked_by = :owner FOR UPDATE",
            nativeQuery = true)
    Optional<DispatchJob> lockClaim(@Param("id") UUID id, @Param("owner") String owner);

    // Stop as soon as the threshold is reached. Active assignments and live offers are covered.
    @Query(value = """
            SELECT count(*) FROM (
                SELECT o.id FROM orders o
                WHERE o.restaurant_id = :shop AND o.status = 'READY'
                  AND NOT EXISTS (SELECT 1 FROM order_assignments a WHERE a.order_id = o.id)
                  AND NOT EXISTS (SELECT 1 FROM rider_offers f WHERE f.order_id = o.id
                                  AND f.status = 'PENDING' AND f.expires_at > CURRENT_TIMESTAMP)
                LIMIT :threshold
            ) waiting
            """, nativeQuery = true)
    int unmetDemand(@Param("shop") UUID shop, @Param("threshold") int threshold);

    boolean existsByOrder_Id(UUID orderId);

    @Query(value = """
            SELECT * FROM dispatch_jobs
            WHERE (status IN ('PENDING', 'RETRY') AND available_at <= :now)
               OR (status = 'PROCESSING' AND locked_at < :staleCutoff)
            ORDER BY available_at ASC
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<DispatchJob> claimNext(@Param("now") Instant now,
                                    @Param("staleCutoff") Instant staleCutoff);
}
