package com.deepesh.tomatolive.rider.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RiderLocationResponse(
        String riderId,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant recordedAt
) {
}
