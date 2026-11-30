package com.example.mall.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.mall.port.order.InvalidOrderStateException;
import com.example.mall.port.order.OrderNotFoundException;
import com.example.mall.port.order.OrderPort;
import com.example.mall.port.order.OrderStatus;
import com.example.mall.port.order.PaymentOrderSnapshot;
import com.example.mall.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class OrderIntegrationTest extends IntegrationTestBase {

    @Autowired
    OrderPort orderPort;

    @Test
    void creates_multi_item_order_with_total_amount() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        long b = createProduct(token, "b", 2_500L, 10);

        String orderNumber = createOrder(token, new long[] {a, 2}, new long[] {b, 3});

        mockMvc.perform(get("/api/orders/" + orderNumber).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(2 * 1_000 + 3 * 2_500))
                .andExpect(jsonPath("$.items.length()").value(2));
    }

    @Test
    void duplicate_products_are_merged() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);

        String orderNumber = createOrder(token, new long[] {a, 2}, new long[] {a, 3});

        PaymentOrderSnapshot snapshot = orderPort.getPaymentSnapshot(orderNumber);
        assertThat(snapshot.items()).hasSize(1);
        assertThat(snapshot.items().get(0).quantity()).isEqualTo(5);
        assertThat(snapshot.totalAmount()).isEqualTo(5_000L);
    }

    @Test
    void rejects_invalid_unknown_and_oversized_orders() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 2);

        mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + a + ",\"quantity\":0}]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":999999999,\"quantity\":1}]}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + a + ",\"quantity\":3}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + a + ",\"quantity\":1}]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void other_users_cannot_read_an_order() throws Exception {
        String owner = registerAndLoginAccessToken();
        String stranger = registerAndLoginAccessToken();
        long a = createProduct(owner, "a", 1_000L, 5);
        String orderNumber = createOrder(owner, new long[] {a, 1});

        mockMvc.perform(get("/api/orders/" + orderNumber).header("Authorization", "Bearer " + stranger))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void state_machine_allows_single_transition_from_pending() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 5);

        String paid = createOrder(token, new long[] {a, 1});
        orderPort.markPaid(paid);
        assertThat(orderPort.getPaymentSnapshot(paid).status()).isEqualTo(OrderStatus.PAID);
        assertThatThrownBy(() -> orderPort.markPaid(paid)).isInstanceOf(InvalidOrderStateException.class);
        assertThatThrownBy(() -> orderPort.markCanceled(paid)).isInstanceOf(InvalidOrderStateException.class);

        String canceled = createOrder(token, new long[] {a, 1});
        orderPort.markCanceled(canceled);
        assertThat(orderPort.getPaymentSnapshot(canceled).status()).isEqualTo(OrderStatus.CANCELED);
        assertThatThrownBy(() -> orderPort.markPaid(canceled)).isInstanceOf(InvalidOrderStateException.class);

        assertThatThrownBy(() -> orderPort.markPaid("missing")).isInstanceOf(OrderNotFoundException.class);
        assertThatThrownBy(() -> orderPort.getPaymentSnapshot("missing")).isInstanceOf(OrderNotFoundException.class);
    }
}
