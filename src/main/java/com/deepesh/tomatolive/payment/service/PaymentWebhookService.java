package com.deepesh.tomatolive.payment.service;

import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.entity.OrderStatusHistory;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.payment.dto.PaymentWebhookRequest;
import com.deepesh.tomatolive.payment.entity.PaymentWebhookEvent;
import com.deepesh.tomatolive.payment.repository.PaymentWebhookEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PaymentWebhookService {

    static final String PAYMENT_SUCCEEDED = "payment.succeeded";

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final PaymentWebhookEventRepository paymentWebhookEventRepository;
    private final PaymentWebhookSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;

    public PaymentWebhookService(OrderRepository orderRepository,
                                 OrderStatusHistoryRepository orderStatusHistoryRepository,
                                 PaymentWebhookEventRepository paymentWebhookEventRepository,
                                 PaymentWebhookSignatureVerifier signatureVerifier,
                                 ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.paymentWebhookEventRepository = paymentWebhookEventRepository;
        this.signatureVerifier = signatureVerifier;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void handle(String signatureHeader, byte[] rawBody) {
        signatureVerifier.verify(signatureHeader, rawBody);
        PaymentWebhookRequest request = parse(rawBody);
        validateRequest(request);

        String requestHash = sha256(rawBody);

        Order order = orderRepository.findByIdForUpdate(request.data().orderId())
                .orElseThrow(() -> new ApiException(ErrorCode.ORDER_NOT_FOUND));

        PaymentWebhookEvent existing = paymentWebhookEventRepository.findByProviderEventId(request.id())
                .orElse(null);
        if (existing != null) {
            assertSameEvent(existing, request, requestHash);
            return;
        }

        validateAmount(order, request.data().amount());

        if (order.getPaymentStatus() == PaymentStatus.SUCCEEDED || order.getStatus() != OrderStatus.PAYMENT_PENDING) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_EVENT_CONFLICT);
        }

        OrderStatus previousStatus = order.getStatus();
        order.markPaymentSucceeded();
        order.changeStatus(OrderStatus.PLACED, null);

        try {
            paymentWebhookEventRepository.saveAndFlush(new PaymentWebhookEvent(
                    UUID.randomUUID(),
                    request.id(),
                    request.type(),
                    order.getId(),
                    request.data().amount().setScale(2, RoundingMode.UNNECESSARY),
                    requestHash,
                    Instant.now()
            ));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_EVENT_CONFLICT);
        }

        orderStatusHistoryRepository.save(new OrderStatusHistory(
                UUID.randomUUID(),
                order,
                previousStatus,
                order.getStatus(),
                null,
                "Payment confirmed by webhook event " + request.id(),
                Instant.now()
        ));
    }

    private PaymentWebhookRequest parse(byte[] rawBody) {
        try {
            PaymentWebhookRequest request = objectMapper.readValue(rawBody, PaymentWebhookRequest.class);
            if (request == null) {
                throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_INVALID_PAYLOAD);
            }
            return request;
        } catch (JacksonException ex) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_INVALID_PAYLOAD);
        }
    }

    private void validateRequest(PaymentWebhookRequest request) {
        if (request.id() == null || request.id().isBlank()
                || request.type() == null || request.type().isBlank()
                || request.data() == null
                || request.data().orderId() == null
                || request.data().amount() == null) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_INVALID_PAYLOAD);
        }
        if (!PAYMENT_SUCCEEDED.equals(request.type())) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_INVALID_PAYLOAD);
        }
        if (request.data().amount().scale() > 2 || request.data().amount().signum() < 0) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_INVALID_PAYLOAD);
        }
    }

    private void validateAmount(Order order, BigDecimal amount) {
        BigDecimal expected = order.getTotal().setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal provided = amount.setScale(2, RoundingMode.UNNECESSARY);
        if (expected.compareTo(provided) != 0) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_AMOUNT_MISMATCH);
        }
    }

    private void assertSameEvent(PaymentWebhookEvent existing, PaymentWebhookRequest request, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)
                || !existing.getEventType().equals(request.type())
                || !existing.getOrderId().equals(request.data().orderId())
                || existing.getAmount().compareTo(request.data().amount().setScale(2, RoundingMode.UNNECESSARY)) != 0) {
            throw new ApiException(ErrorCode.PAYMENT_WEBHOOK_EVENT_CONFLICT);
        }
    }

    private String sha256(byte[] rawBody) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawBody));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Unable to hash webhook payload", ex);
        }
    }
}
