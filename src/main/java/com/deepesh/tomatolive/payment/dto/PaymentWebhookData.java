package com.deepesh.tomatolive.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentWebhookData(
        @JsonProperty("order_id") @NotNull UUID orderId,
        @NotNull BigDecimal amount
) {
}
