package com.example.mall.domain.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.mall.domain.payment.client.PgApproval;
import com.example.mall.domain.payment.client.PgClient;
import com.example.mall.domain.payment.client.PgException;
import com.example.mall.domain.payment.repository.PaymentRepository;
import com.example.mall.support.IntegrationTestBase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;

class PaymentFailureIntegrationTest extends IntegrationTestBase {

    @MockitoBean
    PgClient pgClient;

    @Autowired
    PaymentRepository paymentRepository;

    @Test
    void pg_failure_restores_all_stock_and_cancels_order() throws Exception {
        when(pgClient.approve(any())).thenThrow(new PgException("declined"));
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        long b = createProduct(token, "b", 500L, 10);
        String order = createOrder(token, new long[] {a, 3}, new long[] {b, 2});

        MvcResult result = pay(token, UUID.randomUUID().toString(), order, 4_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(json(result, "$.code")).isEqualTo("PAYMENT_FAILED");
        assertThat(orderStatus(token, order)).isEqualTo("CANCELED");
        assertThat(productStock(token, a)).isEqualTo(10);
        assertThat(productStock(token, b)).isEqualTo(10);
    }

    @Test
    void pg_timeout_is_handled_like_a_failure() throws Exception {
        when(pgClient.approve(any())).thenThrow(new PgException("timeout", new java.net.SocketTimeoutException()));
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 5);
        String order = createOrder(token, new long[] {a, 1});

        MvcResult result = pay(token, UUID.randomUUID().toString(), order, 1_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(orderStatus(token, order)).isEqualTo("CANCELED");
        assertThat(productStock(token, a)).isEqualTo(5);
    }

    @Test
    void failed_payment_is_not_cached_and_canceled_order_cannot_be_retried() throws Exception {
        when(pgClient.approve(any())).thenThrow(new PgException("declined"));
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 5);
        String order = createOrder(token, new long[] {a, 1});
        String key = UUID.randomUUID().toString();

        assertThat(pay(token, key, order, 1_000L).getResponse().getStatus()).isEqualTo(502);
        MvcResult retry = pay(token, key, order, 1_000L);

        assertThat(retry.getResponse().getStatus()).isEqualTo(409);
        assertThat(productStock(token, a)).isEqualTo(5);
    }

    @Test
    void pg_is_not_called_when_stock_is_insufficient() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 1);
        String first = createOrder(token, new long[] {a, 1});
        String second = createOrder(token, new long[] {a, 1});
        when(pgClient.approve(any())).thenReturn(new PgApproval("PG-OK"));
        assertThat(pay(token, UUID.randomUUID().toString(), first, 1_000L).getResponse().getStatus()).isEqualTo(200);

        MvcResult result = pay(token, UUID.randomUUID().toString(), second, 1_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        verify(pgClient, org.mockito.Mockito.times(1)).approve(any());
        verify(pgClient, never()).cancel(any());
    }

    @Test
    void pg_timeout_on_multi_item_order_restores_all_stocks_and_records_no_payment() throws Exception {
        when(pgClient.approve(any())).thenThrow(new PgException("timeout", new java.net.SocketTimeoutException()));
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "multi-a", 1_000L, 10);
        long b = createProduct(token, "multi-b", 2_000L, 8);
        String order = createOrder(token, new long[] {a, 2}, new long[] {b, 3}, new long[] {a, 1});

        MvcResult result = pay(token, UUID.randomUUID().toString(), order, 9_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(json(result, "$.code")).isEqualTo("PAYMENT_FAILED");
        assertThat(orderStatus(token, order)).isEqualTo("CANCELED");
        assertThat(productStock(token, a)).isEqualTo(10);
        assertThat(productStock(token, b)).isEqualTo(8);
        assertThat(paymentRepository.countByOrderNumber(order)).isZero();
    }
}
