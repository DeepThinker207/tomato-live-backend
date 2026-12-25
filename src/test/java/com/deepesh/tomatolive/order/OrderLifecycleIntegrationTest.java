package com.deepesh.tomatolive.order;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.dispatch.enums.DispatchJobStatus;
import com.deepesh.tomatolive.dispatch.service.DispatchService;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderLifecycleIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private com.deepesh.tomatolive.payment.config.PaymentWebhookProperties webhook;

    private static final AtomicInteger KEY_SEQUENCE = new AtomicInteger();

    @Autowired
    private OrderCreationService orderCreationService;

    @Autowired
    private DispatchService dispatchService;

    @Autowired
    private RiderProfileRepository riderProfileRepository;

    @Autowired
    private RiderLocationRepository riderLocationRepository;

    @Autowired
    private RiderLocationStore riderLocationStore;

    @Autowired
    private ObjectMapper objectMapper;

    private User customer;
    private User otherCustomer;
    private User restaurantOwner;
    private User otherRestaurantOwner;
    private User rider;
    private User admin;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        otherCustomer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        otherRestaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        rider = track(TestFixtures.createRider(userRepository, passwordEncoder,
                riderProfileRepository, riderLocationRepository, riderLocationStore,
                2, new BigDecimal("28.613900"), new BigDecimal("77.209000")));
        admin = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.ADMIN));
        restaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));
    }

    @Test
    void executesFullLifecycleWithHistoryAndDispatchJob() throws Exception {
        UUID orderId = createOrder();
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));

        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(orderRepository.findById(orderId).orElseThrow().getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(dispatchJobRepository.findByOrder_Id(orderId)).isEmpty();

        updateStatus(orderId, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        updateStatus(orderId, OrderStatus.READY, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));

        assertThat(dispatchJobRepository.findByOrder_Id(orderId))
                .isPresent()
                .get()
                .satisfies(job -> {
                    assertThat(job.getStatus()).isEqualTo(DispatchJobStatus.PENDING);
                    assertThat(job.getAttempts()).isZero();
                    assertThat(job.getAvailableAt()).isNotNull();
                });

        assignRider(orderId);

        updateStatus(orderId, OrderStatus.PICKED_UP, rider.getEmail(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PICKED_UP"));

        updateStatus(orderId, OrderStatus.DELIVERED, rider.getEmail(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        var history = orderStatusHistoryRepository.findByOrder_IdOrderByChangedAtAsc(orderId);
        assertThat(history).extracting(entry -> entry.getNewStatus()).containsExactly(
                OrderStatus.PAYMENT_PENDING, OrderStatus.PLACED, OrderStatus.ACCEPTED,
                OrderStatus.READY, OrderStatus.PICKED_UP, OrderStatus.DELIVERED);
        assertThat(history.get(1).getPreviousStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(history.get(1).getChangedBy()).isNull();
        assertThat(history.get(3).getPreviousStatus()).isEqualTo(OrderStatus.ACCEPTED);
        assertThat(history.get(3).getChangedBy().getId()).isEqualTo(restaurantOwner.getId());
        assertThat(orderRepository.findById(orderId).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void rejectsInvalidBackwardSkippingAndTerminalTransitions() throws Exception {
        UUID pendingOrder = createOrder();
        updateStatus(pendingOrder, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_TRANSITION"));

        UUID readyOrder = createOrder();
        advanceToReady(readyOrder);
        updateStatus(readyOrder, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_TRANSITION"));

        UUID deliveredOrder = createOrder();
        sendSuccessfulPaymentWebhook(deliveredOrder, new BigDecimal("99.00"));
        updateStatus(deliveredOrder, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(deliveredOrder, OrderStatus.READY, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
        assignRider(deliveredOrder);
        updateStatus(deliveredOrder, OrderStatus.PICKED_UP, rider.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(deliveredOrder, OrderStatus.DELIVERED, rider.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(deliveredOrder, OrderStatus.CANCELLED, admin.getEmail(), "Too late")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_TRANSITION"));
        updateStatus(deliveredOrder, OrderStatus.PICKED_UP, rider.getEmail(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_TRANSITION"));

        assertThat(orderRepository.findById(deliveredOrder).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void rejectsAcceptanceBeforePaymentSuccess() throws Exception {
        UUID orderId = createOrder();
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));
        jdbcTemplate.update("UPDATE orders SET payment_status = 'PENDING' WHERE id = ?", orderId);

        updateStatus(orderId, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_COMPLETED"));
    }

    @Test
    void customerCanCancelBeforeAcceptanceWithReason() throws Exception {
        UUID orderId = createOrder();
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));

        updateStatus(orderId, OrderStatus.CANCELLED, customer.getEmail(), "Changed my mind")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(orderRepository.findById(orderId).orElseThrow().getCancellationReason())
                .isEqualTo("Changed my mind");
        assertThat(orderStatusHistoryRepository.findByOrder_IdOrderByChangedAtAsc(orderId))
                .last()
                .satisfies(entry -> {
                    assertThat(entry.getNewStatus()).isEqualTo(OrderStatus.CANCELLED);
                    assertThat(entry.getReason()).isEqualTo("Changed my mind");
                });
    }

    @Test
    void validatesCancellationReasonAndAuthorization() throws Exception {
        UUID customerOrder = createOrder();
        updateStatus(customerOrder, OrderStatus.CANCELLED, customer.getEmail(), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CANCELLATION_REASON_REQUIRED"));

        UUID otherOrder = createOrder();
        updateStatus(otherOrder, OrderStatus.CANCELLED, otherCustomer.getEmail(), "Not mine")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));

        UUID readyOrder = createOrder();
        advanceToReady(readyOrder);

        updateStatus(readyOrder, OrderStatus.CANCELLED, customer.getEmail(), "Too late")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));

        updateStatus(readyOrder, OrderStatus.CANCELLED, restaurantOwner.getEmail(), "Kitchen closed")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void enforcesRoleAndRestaurantOwnership() throws Exception {
        UUID orderId = createOrder();
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));

        updateStatus(orderId, OrderStatus.ACCEPTED, otherRestaurantOwner.getEmail(), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));

        updateStatus(orderId, OrderStatus.ACCEPTED, customer.getEmail(), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));

        updateStatus(orderId, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());

        updateStatus(orderId, OrderStatus.READY, rider.getEmail(), null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));
    }

    @Test
    void requiresAuthenticationAndValidRequestBody() throws Exception {
        UUID orderId = createOrder();
        String body = objectMapper.writeValueAsString(new UpdateOrderStatusRequest(OrderStatus.PLACED, null));

        mockMvc.perform(post("/api/orders/{id}/status", orderId)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/orders/{id}/status", orderId)
                        .with(httpBasic(admin.getEmail(), TestFixtures.TEST_PASSWORD))
                        .contentType("application/json")
                        .content("{\"status\":\"UNKNOWN_STATUS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private UUID createOrder() {
        CreateOrderRequest request = new CreateOrderRequest(restaurant.getId(), List.of(
                new CreateOrderItemRequest("Dosa", 1, new BigDecimal("99.00"))
        ));
        return orderCreationService.createOrder(
                new AuthenticatedActor(customer.getId(), Role.CUSTOMER),
                "lifecycle-key-" + KEY_SEQUENCE.incrementAndGet(),
                request
        ).response().id();
    }

    private void sendSuccessfulPaymentWebhook(UUID orderId, BigDecimal amount) throws Exception {
        String payload = """
                {"id":"evt-%s","type":"payment.succeeded","data":{"order_id":"%s","amount":%s}}
                """.formatted(UUID.randomUUID(), orderId, amount.toPlainString()).trim();
        long timestamp = Instant.now().getEpochSecond();
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", "t=" + timestamp + ",v1=" + hmac(timestamp, payload))
                        .contentType("application/json")
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    private String hmac(long timestamp, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhook.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    }

    private void advanceToReady(UUID orderId) throws Exception {
        sendSuccessfulPaymentWebhook(orderId, new BigDecimal("99.00"));
        updateStatus(orderId, OrderStatus.ACCEPTED, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
        updateStatus(orderId, OrderStatus.READY, restaurantOwner.getEmail(), null)
                .andExpect(status().isOk());
    }

    private void assignRider(UUID orderId) throws Exception {
        String offerId = null;
        for (int attempt = 0; attempt < 5 && offerId == null; attempt++) {
            assertThat(dispatchService.processNextJob()).isTrue();
            String offersJson = mockMvc.perform(get("/api/riders/{id}/offers", rider.getId())
                            .with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            for (var offer : objectMapper.readTree(offersJson).get("offers")) {
                if (offer.get("order_id").asString().equals(orderId.toString())) {
                    offerId = offer.get("offer_id").asString();
                    break;
                }
            }
        }
        assertThat(offerId).as("offer for order " + orderId).isNotNull();
        mockMvc.perform(post("/api/riders/{id}/offers/{offerId}/accept", rider.getId(), offerId)
                        .with(httpBasic(rider.getEmail(), TestFixtures.TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order_id").value(orderId.toString()));
    }

    private org.springframework.test.web.servlet.ResultActions updateStatus(
            UUID orderId, OrderStatus status, String email, String reason) throws Exception {
        String body = objectMapper.writeValueAsString(new UpdateOrderStatusRequest(status, reason));
        return mockMvc.perform(post("/api/orders/{id}/status", orderId)
                .with(httpBasic(email, TestFixtures.TEST_PASSWORD))
                .contentType("application/json")
                .content(body));
    }
}
