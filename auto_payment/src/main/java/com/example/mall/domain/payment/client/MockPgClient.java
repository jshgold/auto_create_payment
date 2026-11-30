package com.example.mall.domain.payment.client;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** 항상 승인하는 Mock PG. 실제 PG 연동 지점. */
@Component
public class MockPgClient implements PgClient {

    @Override
    public PgApproval approve(PgApprovalRequest request) {
        return new PgApproval("PG-" + UUID.randomUUID());
    }

    @Override
    public void cancel(String approvalId) {
        // Mock PG는 취소할 외부 상태가 없다.
    }
}
