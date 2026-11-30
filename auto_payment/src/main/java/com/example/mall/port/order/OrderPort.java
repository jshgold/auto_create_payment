package com.example.mall.port.order;

/**
 * 주문 상태 검증, 승인 완료(PAID)/취소(CANCELED) 전이 및 결제용 데이터 제공 책임만 담당한다.
 */
public interface OrderPort {

    /** 없으면 {@link OrderNotFoundException}. */
    PaymentOrderSnapshot getPaymentSnapshot(String orderNumber);

    /** PENDING_PAYMENT -> PAID. 그 외 상태면 {@link InvalidOrderStateException}. */
    void markPaid(String orderNumber);

    /** PENDING_PAYMENT -> CANCELED. 그 외 상태면 {@link InvalidOrderStateException}. */
    void markCanceled(String orderNumber);
}
