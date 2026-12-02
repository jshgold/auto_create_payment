package com.example.mall.domain.payment.repository;

import com.example.mall.domain.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    long countByOrderNumber(String orderNumber);
}
