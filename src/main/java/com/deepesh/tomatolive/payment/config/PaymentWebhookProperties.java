package com.deepesh.tomatolive.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payment.webhook")
public record PaymentWebhookProperties(
        String secret,
        long toleranceSeconds
) {
}
