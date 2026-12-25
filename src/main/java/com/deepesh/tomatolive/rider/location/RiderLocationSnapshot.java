package com.deepesh.tomatolive.rider.location;

import java.math.BigDecimal;
import java.time.Instant;

public record RiderLocationSnapshot(
        String riderId,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant recordedAt
) {
}
