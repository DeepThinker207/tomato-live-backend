package com.deepesh.tomatolive.dispatch.repository;

import com.deepesh.tomatolive.dispatch.entity.DispatchJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DispatchJobRepository extends JpaRepository<DispatchJob, UUID> {

    Optional<DispatchJob> findByOrder_Id(UUID orderId);

    boolean existsByOrder_Id(UUID orderId);
}
