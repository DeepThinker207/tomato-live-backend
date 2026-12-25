package com.deepesh.tomatolive.payment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PaymentWebhookRequest(
        @NotBlank String id,
        @NotBlank String type,
        @Valid @NotNull PaymentWebhookData data
) {
}
