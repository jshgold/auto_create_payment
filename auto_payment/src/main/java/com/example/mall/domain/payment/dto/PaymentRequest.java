package com.example.mall.domain.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record PaymentRequest(@NotBlank String orderNumber, @Positive long amount) {
}
