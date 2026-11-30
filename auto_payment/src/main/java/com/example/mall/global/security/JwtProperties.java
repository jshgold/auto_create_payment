package com.example.mall.global.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "mall.jwt")
public record JwtProperties(String secret, Duration accessTtl, Duration refreshTtl) {
}
