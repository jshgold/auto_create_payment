package com.example.mall.port.inventory;

import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;

public class InsufficientStockException extends BusinessException {

    public InsufficientStockException(Long productId) {
        super(ErrorCode.INSUFFICIENT_STOCK, "insufficient stock for product " + productId);
    }
}
