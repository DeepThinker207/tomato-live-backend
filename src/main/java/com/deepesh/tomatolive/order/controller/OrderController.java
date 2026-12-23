package com.deepesh.tomatolive.order.controller;

import com.deepesh.tomatolive.order.dto.CreateOrderRequest;
import com.deepesh.tomatolive.order.dto.OrderResponse;
import com.deepesh.tomatolive.order.service.OrderCreationResult;
import com.deepesh.tomatolive.order.service.OrderCreationService;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@Validated
public class OrderController {

    private final OrderCreationService orderCreationService;
    private final AuthenticatedActorResolver actorResolver;

    public OrderController(OrderCreationService orderCreationService, AuthenticatedActorResolver actorResolver) {
        this.orderCreationService = orderCreationService;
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
}
