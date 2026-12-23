package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.dispatch.entity.DispatchJob;
import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.entity.OrderStatusHistory;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.order.service.OrderStatusService;
import com.deepesh.tomatolive.order.service.OrderStatusTransitionValidator;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.entity.User;
import com.deepesh.tomatolive.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderStatusServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Mock
    private DispatchJobRepository dispatchJobRepository;

    @Mock
    private OrderStatusTransitionValidator transitionValidator;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OrderStatusService orderStatusService;

    @Test
    void savesHistoryAndDispatchJobWhenOrderBecomesReady() {
        UUID orderId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Order order = orderWithStatus(orderId, OrderStatus.ACCEPTED);
        AuthenticatedActor actor = new AuthenticatedActor(actorId, Role.RESTAURANT);
        UpdateOrderStatusRequest request = new UpdateOrderStatusRequest(OrderStatus.READY, null);

        when(orderRepository.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(dispatchJobRepository.existsByOrder_Id(orderId)).thenReturn(false);
        when(userRepository.getReferenceById(actorId)).thenReturn(order.getCustomer());

        OrderResponse response = orderStatusService.updateStatus(actor, orderId, request);

        assertThat(response.status()).isEqualTo(OrderStatus.READY);
        verify(transitionValidator).validate(order, OrderStatus.READY, actor, null);

        ArgumentCaptor<OrderStatusHistory> historyCaptor = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(orderStatusHistoryRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getPreviousStatus()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(historyCaptor.getValue().getNewStatus()).isEqualTo(OrderStatus.READY);

        ArgumentCaptor<DispatchJob> jobCaptor = ArgumentCaptor.forClass(DispatchJob.class);
        verify(dispatchJobRepository).save(jobCaptor.capture());
        assertThat(jobCaptor.getValue().getOrder()).isSameAs(order);
    }

    @Test
    void doesNotCreateDispatchJobForNonReadyTransitions() {
        UUID orderId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Order order = orderWithStatus(orderId, OrderStatus.PLACED);
        AuthenticatedActor actor = new AuthenticatedActor(actorId, Role.RESTAURANT);
        UpdateOrderStatusRequest request = new UpdateOrderStatusRequest(OrderStatus.ACCEPTED, null);

        when(orderRepository.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(userRepository.getReferenceById(actorId)).thenReturn(order.getCustomer());

        OrderResponse response = orderStatusService.updateStatus(actor, orderId, request);

        assertThat(response.status()).isEqualTo(OrderStatus.ACCEPTED);
        verify(orderStatusHistoryRepository).save(any(OrderStatusHistory.class));
        verify(dispatchJobRepository, never()).save(any(DispatchJob.class));
    }

    @Test
    void doesNotDuplicateDispatchJobWhenOneAlreadyExists() {
        UUID orderId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Order order = orderWithStatus(orderId, OrderStatus.ACCEPTED);
        AuthenticatedActor actor = new AuthenticatedActor(actorId, Role.RESTAURANT);

        when(orderRepository.findByIdForUpdate(orderId)).thenReturn(Optional.of(order));
        when(dispatchJobRepository.existsByOrder_Id(orderId)).thenReturn(true);
        when(userRepository.getReferenceById(actorId)).thenReturn(order.getCustomer());

        orderStatusService.updateStatus(actor, orderId, new UpdateOrderStatusRequest(OrderStatus.READY, null));

        verify(dispatchJobRepository, never()).save(any(DispatchJob.class));
    }

    private Order orderWithStatus(UUID orderId, OrderStatus status) {
        User customer = new User(UUID.randomUUID(), "Customer", "c@example.com", "hash", Role.CUSTOMER);
        Restaurant restaurant = new Restaurant(UUID.randomUUID(), null, "Restaurant", "Address",
                new BigDecimal("28.613900"), new BigDecimal("77.209000"), true);
        Order order = new Order(orderId, customer, restaurant,
                status, PaymentStatus.SUCCEEDED, new BigDecimal("250.00"), "INR");
        order.addItem(new com.deepesh.tomatolive.order.entity.OrderItem(
                UUID.randomUUID(), "Meal", 1, new BigDecimal("250.00"), new BigDecimal("250.00")));
        return order;
    }
}
