package com.deepesh.tomatolive.order.dto;

import com.deepesh.tomatolive.order.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateOrderStatusRequest(
        @NotNull OrderStatus status,
        @Size(max = 500) String reason
) {
}
