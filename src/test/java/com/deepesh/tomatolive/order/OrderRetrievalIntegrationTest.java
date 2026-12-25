package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.service.OrderCreationService;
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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderRetrievalIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private OrderCreationService orderCreationService;

    private User customer;
    private User otherCustomer;
    private User restaurantOwner;
    private User otherRestaurantOwner;
    private User admin;
    private User rider;
    private Restaurant restaurant;
    private UUID orderId;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        otherCustomer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        otherRestaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        admin = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.ADMIN));
        rider = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RIDER));
        restaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));

        CreateOrderRequest request = new CreateOrderRequest(restaurant.getId(), List.of(
                new CreateOrderItemRequest("Burger", 2, new BigDecimal("120.00")),
                new CreateOrderItemRequest("Fries", 1, new BigDecimal("45.50"))
        ));
        orderId = orderCreationService.createOrder(
                new AuthenticatedActor(customer.getId(), Role.CUSTOMER), "retrieval-seed", request)
                .response().id();
    }

    @Test
    void ownerRetrievesOrderWithItems() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId.toString()))
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"))
                .andExpect(jsonPath("$.total").value(285.50))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].itemName").value("Burger"))
                .andExpect(jsonPath("$.items[0].subtotal").value(240.00))
                .andExpect(jsonPath("$.items[1].itemName").value("Fries"));
    }

    @Test
    void returnsNotFoundForMissingOrder() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", UUID.randomUUID())
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void hidesOrderFromAnotherCustomer() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(otherCustomer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void allowsOwnerRestaurantAndAdminButNotOtherRestaurantOrRider() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(restaurantOwner.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId.toString()));

        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(admin.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(otherRestaurantOwner.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isNotFound());
    }

    @Test
    void requiresAuthenticationAndValidUuid() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", orderId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/orders/{id}", orderId)
                        .header("Authorization", "Bearer malformed.token.value"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/orders/{id}", "not-a-uuid")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }
}
