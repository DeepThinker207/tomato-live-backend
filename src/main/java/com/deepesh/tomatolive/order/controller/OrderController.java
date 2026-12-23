package com.deepesh.tomatolive.order.controller;

import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.dto.UpdateOrderStatusRequest;
import com.deepesh.tomatolive.order.service.OrderCreationResult;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.order.service.OrderQueryService;
import com.deepesh.tomatolive.order.service.OrderStatusService;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@Validated
public class OrderController {

    private final OrderCreationService orderCreationService;
    private final OrderQueryService orderQueryService;
    private final OrderStatusService orderStatusService;
    private final AuthenticatedActorResolver actorResolver;

    public OrderController(OrderCreationService orderCreationService,
                           OrderQueryService orderQueryService,
                           OrderStatusService orderStatusService,
                           AuthenticatedActorResolver actorResolver) {
        this.orderCreationService = orderCreationService;
        this.orderQueryService = orderQueryService;
        this.orderStatusService = orderStatusService;
        this.actorResolver = actorResolver;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        AuthenticatedActor actor = actorResolver.resolve();
        OrderCreationResult result = orderCreationService.createOrder(actor, idempotencyKey, request);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(result.response());
    }

    @GetMapping("/{id}")
    public OrderResponse getOrder(@PathVariable UUID id) {
        return orderQueryService.getOrder(actorResolver.resolve(), id);
    }

    @PostMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable UUID id,
                                      @Valid @RequestBody UpdateOrderStatusRequest request) {
        return orderStatusService.updateStatus(actorResolver.resolve(), id, request);
    }
}
