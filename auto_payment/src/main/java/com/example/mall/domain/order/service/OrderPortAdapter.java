package com.example.mall.domain.order.service;

import com.example.mall.domain.order.entity.Order;
import com.example.mall.domain.order.repository.OrderRepository;
import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;
import com.example.mall.port.order.InvalidOrderStateException;
import com.example.mall.port.order.OrderItemSnapshot;
import com.example.mall.port.order.OrderNotFoundException;
import com.example.mall.port.order.OrderPort;
import com.example.mall.port.order.OrderStatus;
import com.example.mall.port.order.PaymentOrderSnapshot;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link OrderPort} 구현체(Adapter). */
@Service
public class OrderPortAdapter implements OrderPort {

    private final OrderRepository orderRepository;

    public OrderPortAdapter(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentOrderSnapshot getPaymentSnapshot(String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new OrderNotFoundException(orderNumber));
        return new PaymentOrderSnapshot(
                order.getOrderNumber(),
                order.getUserId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getItems().stream()
                        .map(i -> new OrderItemSnapshot(i.getProductId(), i.getQuantity()))
                        .toList());
    }

    @Override
    @Transactional
    public void markPaid(String orderNumber) {
        transition(orderNumber, OrderStatus.PAID);
    }

    @Override
    @Transactional
    public void markCanceled(String orderNumber) {
        transition(orderNumber, OrderStatus.CANCELED);
    }

    private void transition(String orderNumber, OrderStatus target) {
        try {
            if (orderRepository.transition(orderNumber, OrderStatus.PENDING_PAYMENT, target) == 1) {
                return;
            }
            Order current = orderRepository.findByOrderNumber(orderNumber)
                    .orElseThrow(() -> new OrderNotFoundException(orderNumber));
            throw new InvalidOrderStateException(orderNumber, current.getStatus());
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "order update failed");
        }
    }
}
