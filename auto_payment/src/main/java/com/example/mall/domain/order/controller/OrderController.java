package com.example.mall.domain.order.controller;

import com.example.mall.domain.order.dto.CreateOrderRequest;
import com.example.mall.domain.order.dto.OrderResponse;
import com.example.mall.domain.order.service.OrderService;
import com.example.mall.global.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal UserPrincipal principal,
                                                @Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.create(principal.userId(), request));
    }

    @GetMapping("/{orderNumber}")
    public OrderResponse get(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String orderNumber) {
        return orderService.get(principal.userId(), orderNumber);
    }
}
