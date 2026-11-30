package com.example.mall.domain.auth.service;

import java.time.Duration;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

/** 유저별 유효(미사용) Refresh Token jti 집합을 Redis에 보관한다. */
@Component
public class RefreshTokenStore {

    private final RedissonClient redisson;

    public RefreshTokenStore(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public void register(Long userId, String jti, Duration ttl) {
        RSet<String> set = activeSet(userId);
        set.add(jti);
        set.expire(ttl);
    }

    /** 원자적으로 jti를 소비한다. 이미 폐기/미등록이면 false. */
    public boolean consume(Long userId, String jti) {
        return activeSet(userId).remove(jti);
    }

    public void revokeAll(Long userId) {
        activeSet(userId).delete();
    }

    private RSet<String> activeSet(Long userId) {
        return redisson.getSet("auth:refresh:" + userId, StringCodec.INSTANCE);
    }
}
