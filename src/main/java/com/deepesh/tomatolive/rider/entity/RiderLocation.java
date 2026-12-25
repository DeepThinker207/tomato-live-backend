package com.deepesh.tomatolive.rider.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_locations")
public class RiderLocation extends Auditable {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    protected RiderLocation() {
    }

    public RiderLocation(UUID userId, BigDecimal latitude, BigDecimal longitude, Instant recordedAt) {
        this.userId = userId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.recordedAt = recordedAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void update(BigDecimal latitude, BigDecimal longitude, Instant recordedAt) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.recordedAt = recordedAt;
    }
}
