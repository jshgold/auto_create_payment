package com.example.mall.domain.payment.dto;

import com.example.mall.domain.payment.entity.PaymentStatus;

public record PaymentResponse(String orderNumber, long amount, PaymentStatus status, String approvalId) {
}
