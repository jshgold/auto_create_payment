package com.example.mall.domain.payment.controller;

import com.example.mall.domain.payment.dto.PaymentRequest;
import com.example.mall.domain.payment.dto.PaymentResponse;
import com.example.mall.domain.payment.service.PaymentFacade;
import com.example.mall.global.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentFacade paymentFacade;

    public PaymentController(PaymentFacade paymentFacade) {
        this.paymentFacade = paymentFacade;
    }

    @PostMapping
    public PaymentResponse pay(@AuthenticationPrincipal UserPrincipal principal,
                               @RequestHeader("Idempotency-Key") String idempotencyKey,
                               @Valid @RequestBody PaymentRequest request) {
        return paymentFacade.pay(principal.userId(), idempotencyKey, request);
    }
}
