package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.order.enums.OrderStatus;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(OrderStatus.PAYMENT_PENDING,
                Set.of(OrderStatus.PLACED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PLACED,
                Set.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.ACCEPTED,
                Set.of(OrderStatus.READY, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.READY,
                Set.of(OrderStatus.PICKED_UP, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PICKED_UP, Set.of(OrderStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(OrderStatus.DELIVERED, Set.of());
        ALLOWED_TRANSITIONS.put(OrderStatus.CANCELLED, Set.of());
    }

    private OrderStateMachine() {
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }
}
