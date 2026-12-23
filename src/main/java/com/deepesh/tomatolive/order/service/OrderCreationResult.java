package com.deepesh.tomatolive.order.service;

import com.deepesh.tomatolive.order.dto.OrderResponse;

public record OrderCreationResult(OrderResponse response, boolean replayed) {
}
