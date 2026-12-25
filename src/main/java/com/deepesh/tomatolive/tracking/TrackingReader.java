package com.deepesh.tomatolive.tracking;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.enums.AssignmentStatus;
import com.deepesh.tomatolive.dispatch.repository.OrderAssignmentRepository;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.rider.location.RiderLocationSnapshot;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TrackingReader {
    public record Change(OrderStatus status, Instant at) {}
    public record Snapshot(UUID orderId, OrderStatus status, PaymentStatus paymentStatus,
                           UUID riderId, RiderLocationSnapshot location, Long pickupEtaSeconds, Long deliveryEtaSeconds,
                           List<Change> history) {}

    private final OrderRepository orders;
    private final OrderAssignmentRepository assignments;
    private final RiderLocationStore locations;
    private final OrderStatusHistoryRepository history;

    private final double speedKmh;

    public TrackingReader(OrderRepository orders, OrderAssignmentRepository assignments,
                          RiderLocationStore locations, OrderStatusHistoryRepository history,
                          @org.springframework.beans.factory.annotation.Value("${RIDER_SPEED_KMH:20}") double speedKmh) {
        if (!Double.isFinite(speedKmh) || speedKmh <= 0) throw new IllegalArgumentException("Invalid rider speed");
        this.speedKmh = speedKmh;
        this.orders = orders;
        this.assignments = assignments;
        this.locations = locations;
        this.history = history;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Snapshot read(AuthenticatedActor actor, UUID id) {
        if (actor.role() != Role.CUSTOMER) throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        var order = orders.findById(id).filter(o -> o.getCustomerId().equals(actor.userId()))
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        UUID rider = assignments.findByOrder_Id(id).filter(a -> a.getStatus() == AssignmentStatus.ACTIVE)
                .map(a -> a.getRider().getId()).orElse(null);
        var point = rider != null && locations.isOnline(rider, Instant.now())
                ? locations.findLatest(rider).orElse(null) : null;
        var shop = order.getRestaurant();
        Long pickup = null;
        Long delivery = null;
        if (order.getStatus() == OrderStatus.DELIVERED) {
            delivery = 0L;
        } else if (point != null && (order.getStatus() == OrderStatus.READY
                || order.getStatus() == OrderStatus.PICKED_UP)) {
            double lat = point.latitude().doubleValue();
            double lng = point.longitude().doubleValue();
            double remaining = 0;
            if (order.getStatus() == OrderStatus.READY) {
                remaining = kilometers(lat, lng, shop.getLatitude().doubleValue(), shop.getLongitude().doubleValue());
                pickup = seconds(remaining);
                lat = shop.getLatitude().doubleValue();
                lng = shop.getLongitude().doubleValue();
            }
            if (order.getDeliveryLatitude() != null) {
                delivery = seconds(remaining + kilometers(lat, lng, order.getDeliveryLatitude().doubleValue(),
                        order.getDeliveryLongitude().doubleValue()));
            }
        }
        var changes = history.findByOrder_IdOrderByChangedAtAsc(id).stream()
                .map(h -> new Change(h.getNewStatus(), h.getChangedAt())).toList();
        return new Snapshot(id, order.getStatus(), order.getPaymentStatus(), rider, point, pickup, delivery, changes);
    }

    private long seconds(double kilometers) {
        return Math.round(kilometers * 3600 / speedKmh);
    }

    // Haversine great-circle distance.
    public static double kilometers(double fromLat, double fromLng, double lat, double lng) {
        double a = Math.toRadians(fromLat);
        double b = Math.toRadians(lat);
        double dl = Math.toRadians(lng - fromLng);
        double h = Math.pow(Math.sin((b - a) / 2), 2)
                + Math.cos(a) * Math.cos(b) * Math.pow(Math.sin(dl / 2), 2);
        return 2 * 6371 * Math.asin(Math.sqrt(Math.min(1, h)));
    }
}
