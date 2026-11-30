package com.example.mall.domain.payment.client;

public interface PgClient {

    /** 외부 PG 승인 호출. 실패/타임아웃 시 {@link PgException}. 반드시 트랜잭션 밖에서 호출한다. */
    PgApproval approve(PgApprovalRequest request);

    /** 승인 취소(best effort). */
    void cancel(String approvalId);
}
