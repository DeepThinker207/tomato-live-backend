package com.deepesh.tomatolive.order.entity;

import com.deepesh.tomatolive.common.entity.Auditable;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.user.entity.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order extends Auditable {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "restaurant_id", nullable = false)
    private Restaurant restaurant;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 30)
    private PaymentStatus paymentStatus;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("createdAt ASC")
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
    }

    private BigDecimal deliveryLatitude;
    private BigDecimal deliveryLongitude;

    public BigDecimal getDeliveryLatitude() { return deliveryLatitude; }
    public BigDecimal getDeliveryLongitude() { return deliveryLongitude; }

    public Order(UUID id, User customer, Restaurant restaurant, BigDecimal total, String currency,
                 BigDecimal deliveryLatitude, BigDecimal deliveryLongitude) {
        this(id, customer, restaurant, total, currency);
        this.deliveryLatitude = deliveryLatitude;
        this.deliveryLongitude = deliveryLongitude;
    }

    public Order(UUID id, User customer, Restaurant restaurant, BigDecimal total, String currency) {
        this.id = id;
        this.customer = customer;
        this.restaurant = restaurant;
        this.status = OrderStatus.PAYMENT_PENDING;
        this.paymentStatus = PaymentStatus.PENDING;
        this.total = total;
        this.currency = currency;
    }

    public Order(UUID id, User customer, Restaurant restaurant, OrderStatus status,
                 PaymentStatus paymentStatus, BigDecimal total, String currency) {
        this.id = id;
        this.customer = customer;
        this.restaurant = restaurant;
        this.status = status;
        this.paymentStatus = paymentStatus;
        this.total = total;
        this.currency = currency;
    }

    public void addItem(OrderItem item) {
        items.add(item);
        item.assignOrder(this);
    }

    public void changeStatus(OrderStatus newStatus, String cancellationReason) {
        this.status = newStatus;
        if (newStatus == OrderStatus.CANCELLED) {
            this.cancellationReason = cancellationReason;
        }
    }

    public void markPaymentSucceeded() {
        this.paymentStatus = PaymentStatus.SUCCEEDED;
    }

    public UUID getId() {
        return id;
    }

    public User getCustomer() {
        return customer;
    }

    public UUID getCustomerId() {
        return customer.getId();
    }

    public Restaurant getRestaurant() {
        return restaurant;
    }

    public UUID getRestaurantId() {
        return restaurant.getId();
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public String getCurrency() {
        return currency;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
