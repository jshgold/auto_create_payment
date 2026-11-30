package com.example.mall.port.order;

import java.util.List;

public record PaymentOrderSnapshot(
        String orderNumber,
        Long userId,
        OrderStatus status,
        long totalAmount,
        List<OrderItemSnapshot> items) {
}
