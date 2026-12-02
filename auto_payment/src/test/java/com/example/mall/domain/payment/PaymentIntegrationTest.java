package com.example.mall.domain.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.mall.domain.payment.repository.PaymentRepository;
import com.example.mall.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

class PaymentIntegrationTest extends IntegrationTestBase {

    @Autowired
    PaymentRepository paymentRepository;

    @Test
    void successful_payment_marks_order_paid_and_deducts_stock() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        long b = createProduct(token, "b", 2_000L, 10);
        String order = createOrder(token, new long[] {a, 2}, new long[] {b, 1});

        MvcResult result = pay(token, UUID.randomUUID().toString(), order, 4_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(result, "$.status")).isEqualTo("APPROVED");
        assertThat(json(result, "$.approvalId")).startsWith("PG-");
        assertThat(orderStatus(token, order)).isEqualTo("PAID");
        assertThat(productStock(token, a)).isEqualTo(8);
        assertThat(productStock(token, b)).isEqualTo(9);
    }

    @Test
    void same_idempotency_key_returns_cached_response_without_second_deduction() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        String order = createOrder(token, new long[] {a, 3});
        String key = UUID.randomUUID().toString();

        MvcResult first = pay(token, key, order, 3_000L);
        MvcResult second = pay(token, key, order, 3_000L);

        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        assertThat(second.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(second, "$.approvalId")).isEqualTo(json(first, "$.approvalId"));
        assertThat(productStock(token, a)).isEqualTo(7);
        assertThat(paymentRepository.countByOrderNumber(order)).isEqualTo(1);
    }

    @Test
    void concurrent_requests_with_same_idempotency_key_approve_exactly_once() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "idem-concurrent", 1_000L, 10);
        String order = createOrder(token, new long[] {a, 2});
        String key = UUID.randomUUID().toString();

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return pay(token, key, order, 2_000L).getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(60, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(statuses).allMatch(s -> s == 200 || s == 409);
        assertThat(statuses).contains(200);
        assertThat(orderStatus(token, order)).isEqualTo("PAID");
        assertThat(productStock(token, a)).isEqualTo(8);
        assertThat(paymentRepository.countByOrderNumber(order)).isEqualTo(1);
    }

    @Test
    void missing_idempotency_key_is_rejected() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        String order = createOrder(token, new long[] {a, 1});

        int status = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/payments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + order + "\",\"amount\":1000}"))
                .andReturn().getResponse().getStatus();

        assertThat(status).isEqualTo(400);
        assertThat(orderStatus(token, order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void amount_mismatch_is_rejected_without_side_effects() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        String order = createOrder(token, new long[] {a, 2});

        MvcResult result = pay(token, UUID.randomUUID().toString(), order, 1L);

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(result, "$.code")).isEqualTo("AMOUNT_MISMATCH");
        assertThat(productStock(token, a)).isEqualTo(10);
        assertThat(orderStatus(token, order)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void other_users_order_cannot_be_paid() throws Exception {
        String owner = registerAndLoginAccessToken();
        String stranger = registerAndLoginAccessToken();
        long a = createProduct(owner, "a", 1_000L, 10);
        String order = createOrder(owner, new long[] {a, 1});

        MvcResult result = pay(stranger, UUID.randomUUID().toString(), order, 1_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
        assertThat(productStock(owner, a)).isEqualTo(10);
    }

    @Test
    void paid_order_cannot_be_paid_again_with_a_new_key() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 10);
        String order = createOrder(token, new long[] {a, 1});
        pay(token, UUID.randomUUID().toString(), order, 1_000L);

        MvcResult again = pay(token, UUID.randomUUID().toString(), order, 1_000L);

        assertThat(again.getResponse().getStatus()).isEqualTo(409);
        assertThat(productStock(token, a)).isEqualTo(9);
    }

    @Test
    void insufficient_stock_at_payment_time_returns_400_and_keeps_order_pending() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 1_000L, 1);
        String first = createOrder(token, new long[] {a, 1});
        String second = createOrder(token, new long[] {a, 1});
        assertThat(pay(token, UUID.randomUUID().toString(), first, 1_000L).getResponse().getStatus()).isEqualTo(200);

        MvcResult result = pay(token, UUID.randomUUID().toString(), second, 1_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(result, "$.code")).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(orderStatus(token, second)).isEqualTo("PENDING_PAYMENT");
        assertThat(productStock(token, a)).isZero();
    }

    @Test
    void multi_item_payment_rolls_back_every_item_when_one_is_short() throws Exception {
        String token = registerAndLoginAccessToken();
        long plenty = createProduct(token, "plenty", 1_000L, 10);
        long scarce = createProduct(token, "scarce", 1_000L, 1);
        String drain = createOrder(token, new long[] {scarce, 1});
        String multi = createOrder(token, new long[] {plenty, 5}, new long[] {scarce, 1});
        assertThat(pay(token, UUID.randomUUID().toString(), drain, 1_000L).getResponse().getStatus()).isEqualTo(200);

        MvcResult result = pay(token, UUID.randomUUID().toString(), multi, 6_000L);

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(productStock(token, plenty)).isEqualTo(10);
        assertThat(productStock(token, scarce)).isZero();
    }

    @Test
    void opposite_item_orders_paid_concurrently_do_not_deadlock() throws Exception {
        String token = registerAndLoginAccessToken();
        long p1 = createProduct(token, "p1", 1_000L, 100);
        long p2 = createProduct(token, "p2", 1_000L, 100);
        int pairs = 20;
        List<String> orders = new ArrayList<>();
        for (int i = 0; i < pairs; i++) {
            orders.add(createOrder(token, new long[] {p1, 1}, new long[] {p2, 1}));
            orders.add(createOrder(token, new long[] {p2, 1}, new long[] {p1, 1}));
        }

        List<Integer> statuses = payConcurrently(token, orders, 2_000L);

        assertThat(statuses).allMatch(s -> s == 200);
        assertThat(productStock(token, p1)).isEqualTo(100 - orders.size());
        assertThat(productStock(token, p2)).isEqualTo(100 - orders.size());
    }

    @Test
    void hundred_concurrent_payments_for_the_same_product_never_oversell() throws Exception {
        String token = registerAndLoginAccessToken();
        int stock = 30;
        int requests = 100;
        long product = createProduct(token, "hot-item", 1_000L, stock);
        List<String> orders = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            orders.add(createOrder(token, new long[] {product, 1}));
        }

        List<Integer> statuses = payConcurrently(token, orders, 1_000L);

        long ok = statuses.stream().filter(s -> s == 200).count();
        long rejected = statuses.stream().filter(s -> s == 400).count();
        assertThat(ok).isEqualTo(stock);
        assertThat(rejected).isEqualTo(requests - stock);
        assertThat(productStock(token, product)).isZero();

        int paid = 0;
        for (String order : orders) {
            if ("PAID".equals(orderStatus(token, order))) {
                paid++;
            }
        }
        assertThat(paid).isEqualTo(stock);
    }

    private List<Integer> payConcurrently(String token, List<String> orders, long amount) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(orders.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (String order : orders) {
            Callable<Integer> task = () -> {
                start.await();
                return pay(token, UUID.randomUUID().toString(), order, amount).getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(120, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();
        return statuses;
    }
}
