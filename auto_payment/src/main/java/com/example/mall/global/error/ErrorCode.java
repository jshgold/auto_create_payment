package com.example.mall.global.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    INVALID_TOKEN(HttpStatus.UNAUTHORIZED),
    TOKEN_REUSE_DETECTED(HttpStatus.UNAUTHORIZED),
    DUPLICATE_EMAIL(HttpStatus.CONFLICT),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND),
    INSUFFICIENT_STOCK(HttpStatus.BAD_REQUEST),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND),
    INVALID_ORDER_STATE(HttpStatus.CONFLICT),
    AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST),
    DUPLICATE_PAYMENT_REQUEST(HttpStatus.CONFLICT),
    LOCK_ACQUISITION_FAILED(HttpStatus.SERVICE_UNAVAILABLE),
    PAYMENT_FAILED(HttpStatus.BAD_GATEWAY),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
