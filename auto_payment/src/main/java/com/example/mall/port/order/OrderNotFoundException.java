package com.example.mall.port.order;

import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;

public class OrderNotFoundException extends BusinessException {

    public OrderNotFoundException(String orderNumber) {
        super(ErrorCode.ORDER_NOT_FOUND, "order not found: " + orderNumber);
    }
}
