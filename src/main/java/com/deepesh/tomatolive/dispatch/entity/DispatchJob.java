package com.deepesh.tomatolive.dispatch.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import com.deepesh.tomatolive.dispatch.enums.DispatchJobStatus;
import com.deepesh.tomatolive.order.entity.Order;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "dispatch_jobs")
public class DispatchJob extends Auditable {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DispatchJobStatus status;

    @Column(name = "attempts", nullable = false)
    private Integer attempts;

    @Column(name = "available_at", nullable = false)
    private Instant availableAt;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "locked_by", length = 100)
    private String lockedBy;

    @Column(name = "last_error")
    private String lastError;

    protected DispatchJob() {
    }

    public DispatchJob(UUID id, Order order, Instant availableAt) {
        this.id = id;
        this.order = order;
        this.status = DispatchJobStatus.PENDING;
        this.attempts = 0;
        this.availableAt = availableAt;
    }

    public UUID getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public DispatchJobStatus getStatus() {
        return status;
    }

    public Integer getAttempts() {
        return attempts;
    }

    public Instant getAvailableAt() {
        return availableAt;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public String getLockedBy() {
        return lockedBy;
    }

    public String getLastError() {
        return lastError;
    }

    public void markProcessing(Instant now, String workerId) {
        this.status = DispatchJobStatus.PROCESSING;
        this.attempts = this.attempts + 1;
        this.lockedAt = now;
        this.lockedBy = workerId;
    }

    public void markCompleted() {
        this.status = DispatchJobStatus.COMPLETED;
        this.lockedAt = null;
        this.lockedBy = null;
        this.lastError = null;
    }

    public void markRetry(Instant availableAt, String lastError) {
        this.status = DispatchJobStatus.RETRY;
        this.availableAt = availableAt;
        this.lockedAt = null;
        this.lockedBy = null;
        this.lastError = lastError;
    }

    public void markFailed(String lastError) {
        this.status = DispatchJobStatus.FAILED;
        this.lockedAt = null;
        this.lockedBy = null;
        this.lastError = lastError;
    }
}
