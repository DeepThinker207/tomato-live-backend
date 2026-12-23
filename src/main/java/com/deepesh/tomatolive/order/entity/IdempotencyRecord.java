package com.deepesh.tomatolive.order.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import com.deepesh.tomatolive.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

@Entity
@Table(name = "idempotency_records")
public class IdempotencyRecord extends Auditable {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_data", nullable = false, columnDefinition = "jsonb")
    private String responseData;

    protected IdempotencyRecord() {
    }

    public IdempotencyRecord(UUID id, User customer, String idempotencyKey,
                             String requestHash, Order order, String responseData) {
        this.id = id;
        this.customer = customer;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.order = order;
        this.responseData = responseData;
    }

    public UUID getId() {
        return id;
    }

    public User getCustomer() {
        return customer;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Order getOrder() {
        return order;
    }

    public String getResponseData() {
        return responseData;
    }
}
