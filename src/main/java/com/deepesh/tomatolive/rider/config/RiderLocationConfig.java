package com.deepesh.tomatolive.rider.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RiderLocationProperties.class)
public class RiderLocationConfig {
}
