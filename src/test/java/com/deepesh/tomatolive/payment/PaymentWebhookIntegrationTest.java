package com.deepesh.tomatolive.payment;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.support.PostgresIntegrationTest;
import com.deepesh.tomatolive.support.TestFixtures;
import com.deepesh.tomatolive.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentWebhookIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private com.deepesh.tomatolive.payment.config.PaymentWebhookProperties webhook;

    @Autowired
    private OrderCreationService orderCreationService;

    private User customer;
    private User restaurantOwner;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        customer = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.CUSTOMER));
        restaurantOwner = track(TestFixtures.createUser(userRepository, passwordEncoder, Role.RESTAURANT));
        restaurant = track(TestFixtures.createRestaurant(restaurantRepository, restaurantOwner, true));
    }

    @Test
    void validSignedWebhookConfirmsPaymentAndPlacesOrder() throws Exception {
        UUID orderId = createOrder(new BigDecimal("149.00"));
        String body = payload("evt-valid", orderId, new BigDecimal("149.00"));

        postWebhook(body, validSignature(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));

        var order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
    }

    @Test
    void duplicateDeliveryHasNoSecondEffect() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload("evt-dup", orderId, new BigDecimal("99.00"));
        String sig = validSignature(body);

        postWebhook(body, sig).andExpect(status().isOk());
        postWebhook(body, sig).andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE provider_event_id = 'evt-dup'", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_status_history WHERE order_id = ? AND new_status = 'PLACED'",
                Integer.class, orderId)).isEqualTo(1);
    }

    @Test
    void concurrentDeliveriesCommitOnePayment() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload(UUID.randomUUID().toString(), orderId, new BigDecimal("99.00"));
        String signature = validSignature(body);
        postWebhook(body, signature.substring(0, signature.indexOf("v1=") + 3) + "00".repeat(32))
                .andExpect(status().isUnauthorized());
        var start = new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<Void> deliver = () -> {
            start.await(10, java.util.concurrent.TimeUnit.SECONDS);
            postWebhook(body, signature).andExpect(status().isOk());
            return null;
        };
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(deliver);
            var second = pool.submit(deliver);
            first.get();
            second.get();
        }
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment_webhook_events WHERE order_id = ?", Integer.class, orderId))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_status_history WHERE order_id = ? AND new_status = 'PLACED'",
                Integer.class, orderId)).isEqualTo(1);
    }

    @Test
    void changedBodyWithSameSignatureIsRejected() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload("evt-tamper", orderId, new BigDecimal("99.00"));
        String sig = validSignature(body);
        String tampered = body.replace("payment.succeeded", "payment.failed");

        postWebhook(tampered, sig)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PAYMENT_WEBHOOK_SIGNATURE_INVALID"));

        var order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void staleSignatureIsRejected() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload("evt-stale", orderId, new BigDecimal("99.00"));
        long stale = Instant.now().getEpochSecond() - 3600;
        String sig = "t=" + stale + ",v1=" + hmac(stale, body);

        postWebhook(body, sig)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PAYMENT_WEBHOOK_TIMESTAMP_INVALID"));
    }

    @Test
    void amountMismatchIsRejected() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload("evt-amt", orderId, new BigDecimal("9.00"));

        postWebhook(body, validSignature(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_WEBHOOK_AMOUNT_MISMATCH"));

        var order = orderRepository.findById(orderId).orElseThrow();
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void sameEventIdWithDifferentPayloadIsRejected() throws Exception {
        UUID orderId = createOrder(new BigDecimal("99.00"));
        String body = payload("evt-conflict", orderId, new BigDecimal("99.00"));
        postWebhook(body, validSignature(body)).andExpect(status().isOk());

        String differentBody = "{\"id\":\"evt-conflict\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":99.00,\"note\":\"x\"}}";
        postWebhook(differentBody, validSignature(differentBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_WEBHOOK_EVENT_CONFLICT"));
    }

    private org.springframework.test.web.servlet.ResultActions postWebhook(String body, String signature) throws Exception {
        return mockMvc.perform(post("/api/payments/webhook")
                .header("X-Signature", signature)
                .contentType("application/json")
                .content(body));
    }

    private UUID createOrder(BigDecimal amount) {
        CreateOrderRequest request = new CreateOrderRequest(restaurant.getId(), List.of(
                new CreateOrderItemRequest("Item", 1, amount)
        ));
        return orderCreationService.createOrder(new AuthenticatedActor(customer.getId(), Role.CUSTOMER),
                "pay-key-" + UUID.randomUUID(), request).response().id();
    }

    private String payload(String eventId, UUID orderId, BigDecimal amount) {
        return "{\"id\":\"" + eventId + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":" + amount.toPlainString() + "}}";
    }

    private String validSignature(String payload) throws Exception {
        long timestamp = Instant.now().getEpochSecond();
        return "t=" + timestamp + ",v1=" + hmac(timestamp, payload);
    }

    private String hmac(long timestamp, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhook.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    }
}
