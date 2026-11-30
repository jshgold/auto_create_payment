package com.example.mall.domain.payment.service;

import com.example.mall.domain.payment.dto.PaymentResponse;
import com.example.mall.domain.payment.entity.PaymentStatus;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** Redis 기반 결제 멱등성 캐시. 처리 중 마커와 완료 응답을 구분해 저장한다. */
@Component
public class PaymentIdempotencyStore {

    private static final String PROCESSING = "PROCESSING";
    private static final String SEPARATOR = "|";
    private static final Duration PROCESSING_TTL = Duration.ofSeconds(60);
    private static final Duration COMPLETED_TTL = Duration.ofHours(24);

    private final RedissonClient redisson;

    public PaymentIdempotencyStore(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public Optional<PaymentResponse> findCompleted(String key) {
        String value = bucket(key).get();
        if (value == null || PROCESSING.equals(value)) {
            return Optional.empty();
        }
        String[] parts = value.split("\\|", 4);
        return Optional.of(new PaymentResponse(parts[0], Long.parseLong(parts[1]),
                PaymentStatus.valueOf(parts[2]), parts[3]));
    }

    /** 처리 중 마커 선점. 이미 존재하면 false. */
    public boolean begin(String key) {
        return bucket(key).trySet(PROCESSING, PROCESSING_TTL.toSeconds(), TimeUnit.SECONDS);
    }

    public void complete(String key, PaymentResponse response) {
        String value = String.join(SEPARATOR, response.orderNumber(), String.valueOf(response.amount()),
                response.status().name(), response.approvalId());
        bucket(key).set(value, COMPLETED_TTL.toSeconds(), TimeUnit.SECONDS);
    }

    public void abort(String key) {
        bucket(key).delete();
    }

    private RBucket<String> bucket(String key) {
        return redisson.getBucket("payment:idempotency:" + key, StringCodec.INSTANCE);
    }
}
