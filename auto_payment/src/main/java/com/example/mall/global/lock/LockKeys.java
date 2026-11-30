package com.example.mall.global.lock;

public final class LockKeys {

    private LockKeys() {
    }

    public static String product(long productId) {
        return "lock:product:" + productId;
    }
}
