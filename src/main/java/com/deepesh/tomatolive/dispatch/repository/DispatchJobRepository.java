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
