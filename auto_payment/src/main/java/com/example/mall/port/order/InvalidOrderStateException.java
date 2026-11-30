package com.example.mall.port.order;

import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;

public class InvalidOrderStateException extends BusinessException {

    public InvalidOrderStateException(String orderNumber, OrderStatus current) {
        super(ErrorCode.INVALID_ORDER_STATE, "order " + orderNumber + " is in state " + current);
    }
}
