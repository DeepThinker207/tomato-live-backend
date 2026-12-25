package com.deepesh.tomatolive.dispatch.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import com.deepesh.tomatolive.dispatch.enums.AssignmentStatus;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_assignments")
public class OrderAssignment extends Auditable {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rider_id", nullable = false)
    private User rider;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offer_id")
    private RiderOffer offer;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AssignmentStatus status;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    protected OrderAssignment() {
    }

    public OrderAssignment(UUID id, Order order, User rider, RiderOffer offer, Instant assignedAt) {
        this.id = id;
        this.order = order;
        this.rider = rider;
        this.offer = offer;
        this.status = AssignmentStatus.ACTIVE;
        this.assignedAt = assignedAt;
    }

    public UUID getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public User getRider() {
        return rider;
    }

    public RiderOffer getOffer() {
        return offer;
    }

    public AssignmentStatus getStatus() {
        return status;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public void complete() {
        this.status = AssignmentStatus.COMPLETED;
    }

    public void cancel() {
        this.status = AssignmentStatus.CANCELLED;
    }
}
