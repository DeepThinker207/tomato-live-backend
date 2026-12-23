package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrderQueryService {

    private final OrderRepository orderRepository;
    private final OrderAccessPolicy accessPolicy;

    public OrderQueryService(OrderRepository orderRepository, OrderAccessPolicy accessPolicy) {
        this.orderRepository = orderRepository;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(AuthenticatedActor actor, UUID orderId) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));
        accessPolicy.assertCanView(actor, order);
        return OrderResponse.from(order);
    }
}
