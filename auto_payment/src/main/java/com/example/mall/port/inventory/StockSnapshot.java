package com.example.mall.port.inventory;

public record StockSnapshot(Long productId, String name, long unitPrice, int stock) {
}
