package com.deepesh.tomatolive.dispatch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.dispatch")
public record DispatchProperties(
        boolean workerEnabled,
        long pollIntervalMs,
        double searchRadiusKm,
        long offerTimeoutSeconds,
        long retryDelaySeconds,
        long staleJobSeconds
) {
    public DispatchProperties {
        if (pollIntervalMs <= 0) {
            pollIntervalMs = 500;
        }
        if (searchRadiusKm <= 0) {
            searchRadiusKm = 10;
        }
        if (offerTimeoutSeconds <= 0) {
            offerTimeoutSeconds = 30;
        }
        if (retryDelaySeconds <= 0) {
            retryDelaySeconds = 5;
        }
        if (staleJobSeconds <= 0) {
            staleJobSeconds = 60;
        }
    }
}
