package com.deepesh.tomatolive.rider.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "rider_profiles")
public class RiderProfile extends Auditable {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "capacity", nullable = false)
    private int capacity;

    @Column(name = "active_order_count", nullable = false)
    private int activeOrderCount;

    @Column(name = "reserved_offer_count", nullable = false)
    private int reservedOfferCount;

    protected RiderProfile() {
    }

    public RiderProfile(UUID userId, int capacity) {
        this.userId = userId;
        this.capacity = capacity;
        this.activeOrderCount = 0;
        this.reservedOfferCount = 0;
    }

    public UUID getUserId() {
        return userId;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getActiveOrderCount() {
        return activeOrderCount;
    }

    public int getReservedOfferCount() {
        return reservedOfferCount;
    }

    public boolean canReserve() {
        return activeOrderCount + reservedOfferCount < capacity;
    }

    public void reserve() {
        if (!canReserve()) {
            throw new IllegalStateException("Rider capacity is exhausted.");
        }
        reservedOfferCount++;
    }

    public void releaseReservation() {
        if (reservedOfferCount <= 0) {
            throw new IllegalStateException("No reserved offer to release.");
        }
        reservedOfferCount--;
    }

    public void activateReservation() {
        if (reservedOfferCount <= 0 || activeOrderCount >= capacity) {
            throw new IllegalStateException("No reserved offer to activate.");
        }
        reservedOfferCount--;
        activeOrderCount++;
    }

    public void releaseActiveOrder() {
        if (activeOrderCount <= 0) {
            throw new IllegalStateException("No active order to release.");
        }
        activeOrderCount--;
    }
}
