package com.deepesh.tomatolive.dispatch.service;

import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.enums.OrderStatus;

import static com.deepesh.tomatolive.tracking.TrackingReader.kilometers;

final class RouteCompatibility {
    private RouteCompatibility() {}

    static boolean canPair(Order first, Order next) {
        if (first.getStatus() != OrderStatus.READY || next.getStatus() != OrderStatus.READY) return false;
        var a = first.getRestaurant();
        var b = next.getRestaurant();
        double pickup = kilometers(a.getLatitude().doubleValue(), a.getLongitude().doubleValue(),
                b.getLatitude().doubleValue(), b.getLongitude().doubleValue());
        double drop = kilometers(first.getDeliveryLatitude().doubleValue(), first.getDeliveryLongitude().doubleValue(),
                next.getDeliveryLatitude().doubleValue(), next.getDeliveryLongitude().doubleValue());
        if (pickup > 0.5 || drop > 1) return false;
        // A pickup, B pickup, A delivery, B delivery compared with the original direct trip.
        double direct = kilometers(a.getLatitude().doubleValue(), a.getLongitude().doubleValue(),
                first.getDeliveryLatitude().doubleValue(), first.getDeliveryLongitude().doubleValue());
        double middle = kilometers(b.getLatitude().doubleValue(), b.getLongitude().doubleValue(),
                first.getDeliveryLatitude().doubleValue(), first.getDeliveryLongitude().doubleValue());
        return pickup + middle + drop <= direct + Math.min(1, direct * 0.3);
    }
}
