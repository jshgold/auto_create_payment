package com.example.mall.domain.order.entity;

import com.example.mall.port.order.InvalidOrderStateException;
import com.example.mall.port.order.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String orderNumber;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Column(nullable = false)
    private long totalAmount;

    @Column(nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    protected Order() {
    }

    public Order(String orderNumber, Long userId, long totalAmount) {
        this.orderNumber = orderNumber;
        this.userId = userId;
        this.totalAmount = totalAmount;
        this.status = OrderStatus.PENDING_PAYMENT;
        this.createdAt = Instant.now();
    }

    public void addItem(OrderItem item) {
        items.add(item);
    }

    /** 결제 완료 상태로 전이한다. {@code PENDING_PAYMENT} 상태에서만 허용된다. */
    public void markPaid() {
        transitionTo(OrderStatus.PAID);
    }

    /** 주문 취소 상태로 전이한다. {@code PENDING_PAYMENT} 상태에서만 허용된다. */
    public void markCanceled() {
        transitionTo(OrderStatus.CANCELED);
    }

    private void transitionTo(OrderStatus target) {
        if (this.status != OrderStatus.PENDING_PAYMENT
                || (target != OrderStatus.PAID && target != OrderStatus.CANCELED)) {
            throw new InvalidOrderStateException(this.orderNumber, this.status);
        }
        this.status = target;
    }

    public Long getId() {
        return id;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public Long getUserId() {
        return userId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public long getTotalAmount() {
        return totalAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<OrderItem> getItems() {
        return items;
    }
}
