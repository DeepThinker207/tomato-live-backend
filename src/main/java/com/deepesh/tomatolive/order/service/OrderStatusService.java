package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.dispatch.entity.DispatchJob;
import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.entity.OrderStatusHistory;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OrderStatusService {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final DispatchJobRepository dispatchJobRepository;
    private final OrderStatusTransitionValidator transitionValidator;
    private final UserRepository userRepository;

    public OrderStatusService(OrderRepository orderRepository,
                              OrderStatusHistoryRepository orderStatusHistoryRepository,
                              DispatchJobRepository dispatchJobRepository,
                              OrderStatusTransitionValidator transitionValidator,
                              UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.dispatchJobRepository = dispatchJobRepository;
        this.transitionValidator = transitionValidator;
        this.userRepository = userRepository;
    }

    @Transactional
    public OrderResponse updateStatus(AuthenticatedActor actor, UUID orderId,
                                      UpdateOrderStatusRequest request) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));

        OrderStatus previousStatus = order.getStatus();
        transitionValidator.validate(order, request.status(), actor, request.reason());

        order.changeStatus(request.status(), request.reason());
        orderStatusHistoryRepository.save(new OrderStatusHistory(
                UUID.randomUUID(),
                order,
                previousStatus,
                request.status(),
                userRepository.getReferenceById(actor.userId()),
                request.reason(),
                Instant.now()
        ));

        if (request.status() == OrderStatus.READY && !dispatchJobRepository.existsByOrder_Id(orderId)) {
            dispatchJobRepository.save(new DispatchJob(UUID.randomUUID(), order, Instant.now()));
        }

        return OrderResponse.from(order);
    }
}
