package com.deepesh.tomatolive.dispatch.repository;

import com.deepesh.tomatolive.dispatch.entity.OrderAssignment;
import com.deepesh.tomatolive.dispatch.enums.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrderAssignmentRepository extends JpaRepository<OrderAssignment, UUID> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"order", "order.restaurant"})
    java.util.List<OrderAssignment> findByRider_IdAndStatus(UUID riderId, AssignmentStatus status);

    Optional<OrderAssignment> findByOrder_Id(UUID orderId);

    boolean existsByOrder_Id(UUID orderId);

    boolean existsByOrder_IdAndRider_Id(UUID orderId, UUID riderId);

    long countByRider_IdAndStatus(UUID riderId, AssignmentStatus status);
}
