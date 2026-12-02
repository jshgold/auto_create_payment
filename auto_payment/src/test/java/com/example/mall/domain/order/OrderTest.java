package com.example.mall.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.mall.domain.order.entity.Order;
import com.example.mall.port.order.InvalidOrderStateException;
import com.example.mall.port.order.OrderStatus;
import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    void pending_payment_can_transition_to_paid() {
        Order order = new Order("ORD-1", 1L, 10_000L);

        order.markPaid();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void pending_payment_can_transition_to_canceled() {
        Order order = new Order("ORD-2", 1L, 10_000L);

        order.markCanceled();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    }

    @Test
    void paid_order_cannot_transition_again_or_to_canceled() {
        Order order = new Order("ORD-3", 1L, 10_000L);
        order.markPaid();

        assertThatThrownBy(order::markPaid).isInstanceOf(InvalidOrderStateException.class);
        assertThatThrownBy(order::markCanceled).isInstanceOf(InvalidOrderStateException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void canceled_order_cannot_transition_to_paid_or_canceled_again() {
        Order order = new Order("ORD-4", 1L, 10_000L);
        order.markCanceled();

        assertThatThrownBy(order::markPaid).isInstanceOf(InvalidOrderStateException.class);
        assertThatThrownBy(order::markCanceled).isInstanceOf(InvalidOrderStateException.class);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
    }
}
