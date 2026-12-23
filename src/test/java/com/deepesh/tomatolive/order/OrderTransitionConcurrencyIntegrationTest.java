package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.order.service.OrderStatusService;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class OrderTransitionConcurrencyIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private OrderCreationService orderCreationService;

    @Autowired
    private OrderStatusService orderStatusService;

    private User customer;
    private User restaurantOwner;
    private User admin;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        admin = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.ADMIN));
        restaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));
    }

    @Test
    void concurrentReadyTransitionsCreateSingleDispatchJob() throws Exception {
        CreateOrderRequest request = new CreateOrderRequest(restaurant.getId(), List.of(
                new CreateOrderItemRequest("Thali", 1, new BigDecimal("180.00"))
        ));
        UUID orderId = orderCreationService.createOrder(
                new AuthenticatedActor(customer.getId(), Role.CUSTOMER), "concurrent-ready", request)
                .response().id();

        jdbcTemplate.update("UPDATE orders SET payment_status = 'SUCCEEDED' WHERE id = ?", orderId);
        orderStatusService.updateStatus(new AuthenticatedActor(admin.getId(), Role.ADMIN),
                orderId, new UpdateOrderStatusRequest(OrderStatus.PLACED, null));
        orderStatusService.updateStatus(new AuthenticatedActor(restaurantOwner.getId(), Role.RESTAURANT),
                orderId, new UpdateOrderStatusRequest(OrderStatus.ACCEPTED, null));

        AuthenticatedActor actor = new AuthenticatedActor(restaurantOwner.getId(), Role.RESTAURANT);
        UpdateOrderStatusRequest readyRequest = new UpdateOrderStatusRequest(OrderStatus.READY, null);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> first = executor.submit(() -> {
                startLatch.await();
                return orderStatusService.updateStatus(actor, orderId, readyRequest);
            });
            Future<?> second = executor.submit(() -> {
                startLatch.await();
                return orderStatusService.updateStatus(actor, orderId, readyRequest);
            });
            startLatch.countDown();

            int successes = 0;
            int conflicts = 0;
            for (Future<?> future : List.of(first, second)) {
                try {
                    future.get();
                    successes++;
                } catch (java.util.concurrent.ExecutionException ex) {
                    assertThat(ex.getCause()).isInstanceOf(ApiException.class);
                    assertThat(((ApiException) ex.getCause()).getErrorCode())
                            .isEqualTo(ErrorCode.INVALID_ORDER_TRANSITION);
                    conflicts++;
                }
            }

            assertThat(successes).isEqualTo(1);
            assertThat(conflicts).isEqualTo(1);
            assertThat(dispatchJobRepository.findByOrder_Id(orderId)).isPresent();
            assertThat(orderStatusHistoryRepository.findByOrder_IdOrderByChangedAtAsc(orderId).stream()
                    .filter(entry -> entry.getNewStatus() == OrderStatus.READY))
                    .hasSize(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
