package com.example.mall.port.inventory;

import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;

public class ProductNotFoundException extends BusinessException {

    public ProductNotFoundException(Long productId) {
        super(ErrorCode.PRODUCT_NOT_FOUND, "product not found: " + productId);
    }
}
