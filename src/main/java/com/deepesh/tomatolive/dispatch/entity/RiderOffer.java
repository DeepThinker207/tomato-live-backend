package com.deepesh.tomatolive.dispatch.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus;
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
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_offers")
public class RiderOffer extends Auditable {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rider_id", nullable = false)
    private User rider;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RiderOfferStatus status;

    @Column(name = "offered_at", nullable = false)
    private Instant offeredAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    protected RiderOffer() {
    }

    public RiderOffer(UUID id, Order order, User rider, Instant offeredAt, Instant expiresAt) {
        this.id = id;
        this.order = order;
        this.rider = rider;
        this.status = RiderOfferStatus.PENDING;
        this.offeredAt = offeredAt;
        this.expiresAt = expiresAt;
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

    public RiderOfferStatus getStatus() {
        return status;
    }

    public Instant getOfferedAt() {
        return offeredAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }

    public void accept(Instant respondedAt) {
        this.status = RiderOfferStatus.ACCEPTED;
        this.respondedAt = respondedAt;
    }

    public void expire(Instant respondedAt) {
        this.status = RiderOfferStatus.EXPIRED;
        this.respondedAt = respondedAt;
    }

    public void cancel(Instant respondedAt) {
        this.status = RiderOfferStatus.CANCELLED;
        this.respondedAt = respondedAt;
    }
}
