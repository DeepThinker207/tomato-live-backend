package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.order.dto.CreateOrderItemRequest;
import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.entity.IdempotencyRecord;
import com.deepesh.tomatolive.order.entity.Order;
import com.deepesh.tomatolive.order.entity.OrderItem;
import com.deepesh.tomatolive.order.entity.OrderStatusHistory;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.repository.IdempotencyLockRepository;
import com.deepesh.tomatolive.order.repository.IdempotencyRecordRepository;
import com.deepesh.tomatolive.order.repository.OrderRepository;
import com.deepesh.tomatolive.order.repository.OrderStatusHistoryRepository;
import com.deepesh.tomatolive.restaurant.entity.Restaurant;
import com.deepesh.tomatolive.restaurant.repository.RestaurantRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.user.entity.User;
import com.deepesh.tomatolive.user.repository.UserRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderCreationService {

    private static final String DEFAULT_CURRENCY = "INR";

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final IdempotencyLockRepository idempotencyLockRepository;
    private final IdempotencyRequestHasher requestHasher;
    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final ObjectMapper objectMapper;

    public OrderCreationService(OrderRepository orderRepository,
                                OrderStatusHistoryRepository orderStatusHistoryRepository,
                                IdempotencyRecordRepository idempotencyRecordRepository,
                                IdempotencyLockRepository idempotencyLockRepository,
                                IdempotencyRequestHasher requestHasher,
                                UserRepository userRepository,
                                RestaurantRepository restaurantRepository,
                                ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.idempotencyLockRepository = idempotencyLockRepository;
        this.requestHasher = requestHasher;
        this.userRepository = userRepository;
        this.restaurantRepository = restaurantRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OrderCreationResult createOrder(AuthenticatedActor actor, String idempotencyKey,
                                           CreateOrderRequest request) {
        if (actor.role() != Role.CUSTOMER) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }

        idempotencyLockRepository.acquireCustomerKeyLock(actor.userId(), idempotencyKey);

        String requestHash = requestHasher.hash(request);
        Optional<IdempotencyRecord> existing = idempotencyRecordRepository
                .findByCustomer_IdAndIdempotencyKey(actor.userId(), idempotencyKey);
        if (existing.isPresent()) {
            IdempotencyRecord record = existing.get();
            if (!record.getRequestHash().equals(requestHash)) {
                throw new ApiException(ErrorCode.IDEMPOTENCY_KEY_CONFLICT);
            }
            return new OrderCreationResult(deserialize(record.getResponseData()), true);
        }

        User customer = userRepository.findById(actor.userId())
                .orElseThrow(() -> new ApiException(ErrorCode.CUSTOMER_NOT_FOUND));
        Restaurant restaurant = restaurantRepository.findById(request.restaurantId())
                .orElseThrow(() -> new ApiException(ErrorCode.RESTAURANT_NOT_FOUND));
        if (!restaurant.isActive()) {
            throw new ApiException(ErrorCode.RESTAURANT_INACTIVE);
        }

        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        List<OrderItem> items = new ArrayList<>();
        for (CreateOrderItemRequest itemRequest : request.items()) {
            BigDecimal subtotal = itemRequest.unitPrice()
                    .multiply(BigDecimal.valueOf(itemRequest.quantity()))
                    .setScale(2, RoundingMode.UNNECESSARY);
            total = total.add(subtotal);
            // Both subtotal and total use numeric(12,2). Every item price is positive.
            if (total.precision() > 12) throw new ApiException(ErrorCode.VALIDATION_ERROR);
            items.add(new OrderItem(UUID.randomUUID(), itemRequest.itemName(),
                    itemRequest.quantity(), itemRequest.unitPrice(), subtotal));
        }

        Order order = new Order(UUID.randomUUID(), customer, restaurant, total, DEFAULT_CURRENCY,
                request.deliveryLatitude(), request.deliveryLongitude());
        items.forEach(order::addItem);
        orderRepository.save(order);

        orderStatusHistoryRepository.save(new OrderStatusHistory(
                UUID.randomUUID(), order, null, OrderStatus.PAYMENT_PENDING,
                customer, null, Instant.now()));

        OrderResponse response = OrderResponse.from(order);
        String responseJson = serialize(response);
        idempotencyRecordRepository.save(new IdempotencyRecord(
                UUID.randomUUID(), customer, idempotencyKey, requestHash, order, responseJson));

        return new OrderCreationResult(response, false);
    }

    private String serialize(OrderResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Unable to serialize order response", ex);
        }
    }

    private OrderResponse deserialize(String responseJson) {
        try {
            return objectMapper.readValue(responseJson, OrderResponse.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Unable to deserialize stored order response", ex);
        }
    }
}
