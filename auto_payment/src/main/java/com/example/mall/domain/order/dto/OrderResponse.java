package com.example.mall.domain.order.dto;

import com.example.mall.port.order.OrderStatus;
import java.util.List;

public record OrderResponse(String orderNumber, OrderStatus status, long totalAmount, List<OrderItemResponse> items) {
}
