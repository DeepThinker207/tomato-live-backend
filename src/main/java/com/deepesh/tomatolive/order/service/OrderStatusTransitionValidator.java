package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.repository.OrderAssignmentRepository;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.entity.User;
import org.springframework.stereotype.Component;

@Component
public class OrderStatusTransitionValidator {

    private final OrderAssignmentRepository orderAssignmentRepository;

    public OrderStatusTransitionValidator(OrderAssignmentRepository orderAssignmentRepository) {
        this.orderAssignmentRepository = orderAssignmentRepository;
    }

    public void validate(Order order, OrderStatus target, AuthenticatedActor actor, String reason) {
        OrderStatus current = order.getStatus();
        if (!OrderStateMachine.canTransition(current, target)) {
            throw new ApiException(ErrorCode.INVALID_ORDER_TRANSITION);
        }

        assertOwnership(order, target, actor);
        assertRoleAuthorization(order, target, actor);

        if (target == OrderStatus.CANCELLED && (reason == null || reason.isBlank())) {
            throw new ApiException(ErrorCode.CANCELLATION_REASON_REQUIRED);
        }
        if (current == OrderStatus.PAYMENT_PENDING && target == OrderStatus.PLACED
                && order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_COMPLETED);
        }
        if (target == OrderStatus.ACCEPTED && order.getPaymentStatus() != PaymentStatus.SUCCEEDED) {
            throw new ApiException(ErrorCode.PAYMENT_NOT_COMPLETED);
        }
    }

    private void assertOwnership(Order order, OrderStatus target, AuthenticatedActor actor) {
        if (actor.role() == Role.CUSTOMER && !order.getCustomerId().equals(actor.userId())) {
            throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
        }
        if (actor.role() == Role.RESTAURANT) {
            User owner = order.getRestaurant().getOwnerUser();
            if (owner == null || !owner.getId().equals(actor.userId())) {
                throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
            }
        }
        if (actor.role() == Role.RIDER
                && (target == OrderStatus.PICKED_UP || target == OrderStatus.DELIVERED)
                && !orderAssignmentRepository.existsByOrder_IdAndRider_Id(order.getId(), actor.userId())) {
            throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
        }
    }

    private void assertRoleAuthorization(Order order, OrderStatus target, AuthenticatedActor actor) {
        Role role = actor.role();
        if (role == Role.ADMIN) {
            return;
        }
        boolean allowed = switch (target) {
            case ACCEPTED, READY -> role == Role.RESTAURANT;
            case PICKED_UP, DELIVERED -> role == Role.RIDER;
            case CANCELLED -> canCancel(order, role);
            case PAYMENT_PENDING, PLACED -> false;
        };
        if (!allowed) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
    }

    private boolean canCancel(Order order, Role role) {
        OrderStatus current = order.getStatus();
        return switch (role) {
            case CUSTOMER -> current == OrderStatus.PAYMENT_PENDING || current == OrderStatus.PLACED;
            case RESTAURANT -> current == OrderStatus.PAYMENT_PENDING || current == OrderStatus.PLACED
                    || current == OrderStatus.ACCEPTED || current == OrderStatus.READY;
            case ADMIN, RIDER -> false;
        };
    }
}
