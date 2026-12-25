package com.deepesh.tomatolive.payment.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PaymentWebhookProperties.class)
public class PaymentWebhookConfig {
}
