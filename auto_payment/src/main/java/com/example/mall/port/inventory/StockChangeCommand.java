package com.example.mall.port.inventory;

public record StockChangeCommand(Long productId, int quantity) {
}
