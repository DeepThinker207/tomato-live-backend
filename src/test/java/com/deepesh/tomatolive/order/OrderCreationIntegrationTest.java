package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.service.OrderCreationResult;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderCreationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private OrderCreationService orderCreationService;

    @Autowired
    private ObjectMapper objectMapper;

    private User customer;
    private User restaurantOwner;
    private User rider;
    private Restaurant activeRestaurant;
    private Restaurant inactiveRestaurant;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        rider = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RIDER));
        activeRestaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));
        inactiveRestaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, false));
    }

    @Test
    void createsOrderWithPaymentPendingAndExactTotal() throws Exception {
        String body = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "create-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.total").value(77.50))
                .andExpect(jsonPath("$.items.length()").value(2));

        assertThat(orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId())).hasSize(1);
        assertThat(orderStatusHistoryRepository.findAll()).anySatisfy(history -> {
            assertThat(history.getPreviousStatus()).isNull();
            assertThat(history.getNewStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
            assertThat(history.getChangedBy().getId()).isEqualTo(customer.getId());
        });
    }

    @Test
    void validatesAndPersistsDestinationAndDetectsConflictingReplay() throws Exception {
        var base = requestFor(activeRestaurant.getId());
        assertThat(objectMapper.writeValueAsString(base)).doesNotContain("delivery", "destinationComplete");
        for (String pair : List.of("91,10", "12,-181", "12,", ",10", "12,10", "12,11")) {
            var coords = pair.split(",", -1);
            var request = new CreateOrderRequest(base.restaurantId(), base.items(),
                    coords[0].isEmpty() ? null : new BigDecimal(coords[0]),
                    coords[1].isEmpty() ? null : new BigDecimal(coords[1]));
            mockMvc.perform(post("/api/orders")
                            .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                            .header("Idempotency-Key", "destination-key")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(switch (pair) {
                        case "12,10" -> status().isCreated();
                        case "12,11" -> status().isConflict();
                        default -> status().isBadRequest();
                    });
        }
        var stored = orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId()).getFirst();
        assertThat(stored.getDeliveryLatitude()).isEqualByComparingTo("12");
        assertThat(stored.getDeliveryLongitude()).isEqualByComparingTo("10");
    }

    @Autowired
    private org.springframework.security.oauth2.jwt.JwtEncoder encoder;

    @Test
    void requiresUnexpiredBearerWithExplicitExpiry() throws Exception {
        var now = java.time.Instant.now();
        for (boolean expired : List.of(true, false)) {
            var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                    .issuer("tomato-live").subject(customer.getId().toString()).issuedAt(now.minusSeconds(120));
            if (expired) claims.expiresAt(now.minusSeconds(1));
            var header = org.springframework.security.oauth2.jwt.JwsHeader.with(
                    org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
            String bearer = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters
                    .from(header, claims.build())).getTokenValue();
            mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + bearer))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    @Test
    void rejectsNullItemsAndTotalsBeyondDatabasePrecision() throws Exception {
        for (String item : List.of("null", """
                {"itemName":"Coffee","quantity":2,"unitPrice":9999999999.99}
                """)) {
            mockMvc.perform(post("/api/orders").with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                            .header("Idempotency-Key", "invalid-cart")
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"restaurantId":"%s","items":[%s]}
                                    """.formatted(activeRestaurant.getId(), item)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void replaysIdenticalRequestUsingSameIdempotencyKey() throws Exception {
        String body = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));

        String firstId = objectMapper.readTree(mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "replay-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "replay-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(jsonPath("$.total").value(77.50));

        assertThat(orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId())).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM idempotency_records WHERE customer_id = ?", Integer.class, customer.getId())).isOne();
    }

    @Test
    void rejectsConflictingRequestWithSameIdempotencyKey() throws Exception {
        String firstBody = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));
        String differentBody = objectMapper.writeValueAsString(new CreateOrderRequest(
                activeRestaurant.getId(),
                List.of(new CreateOrderItemRequest("Pizza", 1, new BigDecimal("299.00")))));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "conflict-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstBody))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "conflict-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(differentBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));

        assertThat(orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId())).hasSize(1);
    }

    @Test
    void handlesConcurrentDuplicateRequestsWithSameKey() throws Exception {
        CreateOrderRequest request = requestFor(activeRestaurant.getId());
        String key = "concurrent-key";
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<OrderCreationResult> first = executor.submit(() -> {
                startLatch.await();
                return orderCreationService.createOrder(
                        new AuthenticatedActor(customer.getId(), Role.CUSTOMER), key, request);
            });
            Future<OrderCreationResult> second = executor.submit(() -> {
                startLatch.await();
                return orderCreationService.createOrder(
                        new AuthenticatedActor(customer.getId(), Role.CUSTOMER), key, request);
            });
            startLatch.countDown();

            OrderCreationResult resultOne = first.get();
            OrderCreationResult resultTwo = second.get();

            assertThat(resultOne.response().id()).isEqualTo(resultTwo.response().id());
            assertThat(List.of(resultOne.replayed(), resultTwo.replayed()))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId())).hasSize(1);
            assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM idempotency_records WHERE customer_id = ?", Integer.class, customer.getId())).isOne();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void rejectsMissingOrBlankIdempotencyKey() throws Exception {
        String body = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidRequestFields() throws Exception {
        String body = """
                {
                  "items": [
                    {"itemName": "", "quantity": 0, "unitPrice": -5.00}
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "validation-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(4));
    }

    @Test
    void rejectsInactiveAndMissingRestaurants() throws Exception {
        String inactiveBody = objectMapper.writeValueAsString(requestFor(inactiveRestaurant.getId()));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "inactive-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inactiveBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESTAURANT_INACTIVE"));

        String missingBody = objectMapper.writeValueAsString(requestFor(UUID.randomUUID()));

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "missing-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(missingBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESTAURANT_NOT_FOUND"));
    }

    @Test
    void requiresAuthenticationAndCustomerRole() throws Exception {
        String body = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));

        mockMvc.perform(post("/api/orders")
                        .header("Idempotency-Key", "unauthenticated-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/orders")
                        .with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "rider-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));
    }

    @Test
    void differentIdempotencyKeysCreateSeparateOrders() throws Exception {
        String body = objectMapper.writeValueAsString(requestFor(activeRestaurant.getId()));

        String firstId = objectMapper.readTree(mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "key-one")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        String secondId = objectMapper.readTree(mockMvc.perform(post("/api/orders")
                        .with(httpBasic(customer.getEmail(), TestFixtures.TEST_PASSWORD))
                        .header("Idempotency-Key", "key-two")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asString();

        assertThat(firstId).isNotEqualTo(secondId);
        assertThat(orderRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId())).hasSize(2);
    }

    private CreateOrderRequest requestFor(UUID restaurantId) {
        return new CreateOrderRequest(restaurantId, List.of(
                new CreateOrderItemRequest("Margherita Pizza", 2, new BigDecimal("25.00")),
                new CreateOrderItemRequest("Lemonade", 1, new BigDecimal("27.50"))
        ));
    }
}
