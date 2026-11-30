package com.example.mall.domain.payment.client;

public record PgApprovalRequest(String orderNumber, long amount) {
}
