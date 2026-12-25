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
                           UUID riderId, RiderLocationSnapshot location, Long pickupEtaSeconds,
                           List<Change> history) {}

    private final OrderRepository orders;
    private final OrderAssignmentRepository assignments;
    private final RiderLocationStore locations;
    private final OrderStatusHistoryRepository history;

    public TrackingReader(OrderRepository orders, OrderAssignmentRepository assignments,
                          RiderLocationStore locations, OrderStatusHistoryRepository history) {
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
        Long eta = point != null && order.getStatus() == OrderStatus.READY
                ? pickupSeconds(point, shop.getLatitude().doubleValue(), shop.getLongitude().doubleValue()) : null;
        var changes = history.findByOrder_IdOrderByChangedAtAsc(id).stream()
                .map(h -> new Change(h.getNewStatus(), h.getChangedAt())).toList();
        return new Snapshot(id, order.getStatus(), order.getPaymentStatus(), rider, point, eta, changes);
    }

    // Haversine distance at 20 km/h. The order contract has no delivery coordinates.
    static long pickupSeconds(RiderLocationSnapshot point, double lat, double lng) {
        double a = Math.toRadians(point.latitude().doubleValue());
        double b = Math.toRadians(lat);
        double dl = Math.toRadians(lng - point.longitude().doubleValue());
        double h = Math.pow(Math.sin((b - a) / 2), 2)
                + Math.cos(a) * Math.cos(b) * Math.pow(Math.sin(dl / 2), 2);
        return Math.round(2 * 6371 * Math.asin(Math.sqrt(Math.min(1, h))) * 3600 / 20);
    }
}
