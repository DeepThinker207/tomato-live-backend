package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.entity.User;
import org.springframework.stereotype.Component;

@Component
public class OrderAccessPolicy {

    public void assertCanView(AuthenticatedActor actor, Order order) {
        switch (actor.role()) {
            case CUSTOMER -> {
                if (!order.getCustomerId().equals(actor.userId())) {
                    throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
                }
            }
            case RESTAURANT -> {
                User owner = order.getRestaurant().getOwnerUser();
                if (owner == null || !owner.getId().equals(actor.userId())) {
                    throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
                }
            }
            case ADMIN -> {
            }
            case RIDER -> throw new ApiException(ErrorCode.ORDER_NOT_FOUND);
        }
    }
}
