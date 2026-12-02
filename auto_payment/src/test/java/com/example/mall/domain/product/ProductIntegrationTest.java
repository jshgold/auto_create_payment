package com.example.mall.domain.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.mall.port.inventory.InsufficientStockException;
import com.example.mall.port.inventory.InventoryPort;
import com.example.mall.port.inventory.ProductNotFoundException;
import com.example.mall.port.inventory.StockChangeCommand;
import com.example.mall.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;

class ProductIntegrationTest extends IntegrationTestBase {

    @Autowired
    InventoryPort inventoryPort;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Test
    void create_and_query_products() throws Exception {
        String token = registerAndLoginAccessToken();
        long id = createProduct(token, "keyboard", 55_000L, 7);

        mockMvc.perform(get("/api/products/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("keyboard"))
                .andExpect(jsonPath("$.price").value(55_000))
                .andExpect(jsonPath("$.stock").value(7));

        mockMvc.perform(get("/api/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + id + ")]").isNotEmpty());
    }

    @Test
    void unknown_product_is_404_and_auth_is_required() throws Exception {
        String token = registerAndLoginAccessToken();
        mockMvc.perform(get("/api/products/999999999").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
        mockMvc.perform(get("/api/products")).andExpect(status().isUnauthorized());
    }

    @Test
    void create_validates_input() throws Exception {
        String token = registerAndLoginAccessToken();
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"price\":-1,\"stock\":-5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getStocks_returns_snapshots_and_rejects_unknown_products() throws Exception {
        String token = registerAndLoginAccessToken();
        long a = createProduct(token, "a", 100L, 3);
        long b = createProduct(token, "b", 200L, 4);

        var snapshots = inventoryPort.getStocks(List.of(a, b));
        assertThat(snapshots).extracting("productId", "unitPrice", "stock")
                .containsExactly(org.assertj.core.groups.Tuple.tuple(a, 100L, 3),
                        org.assertj.core.groups.Tuple.tuple(b, 200L, 4));

        assertThatThrownBy(() -> inventoryPort.getStocks(List.of(a, 999_999_999L)))
                .isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void reserve_is_all_or_nothing_and_restore_returns_stock() throws Exception {
        String token = registerAndLoginAccessToken();
        long plenty = createProduct(token, "plenty", 100L, 10);
        long scarce = createProduct(token, "scarce", 100L, 1);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(s -> inventoryPort.reserve(List.of(
                new StockChangeCommand(plenty, 5), new StockChangeCommand(scarce, 2)))))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(stockOf(plenty)).isEqualTo(10);
        assertThat(stockOf(scarce)).isEqualTo(1);

        transactionTemplate.executeWithoutResult(s -> inventoryPort.reserve(List.of(
                new StockChangeCommand(plenty, 4), new StockChangeCommand(scarce, 1))));
        assertThat(stockOf(plenty)).isEqualTo(6);
        assertThat(stockOf(scarce)).isZero();

        inventoryPort.restore(List.of(new StockChangeCommand(plenty, 4), new StockChangeCommand(scarce, 1)));
        assertThat(stockOf(plenty)).isEqualTo(10);
        assertThat(stockOf(scarce)).isEqualTo(1);
    }

    @Test
    void concurrent_reserve_never_oversells() throws Exception {
        String token = registerAndLoginAccessToken();
        long id = createProduct(token, "hot", 100L, 10);
        int threads = 30;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    transactionTemplate.executeWithoutResult(s ->
                            inventoryPort.reserve(List.of(new StockChangeCommand(id, 1))));
                    success.incrementAndGet();
                } catch (InsufficientStockException e) {
                    rejected.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        assertThat(success.get()).isEqualTo(10);
        assertThat(rejected.get()).isEqualTo(20);
        assertThat(stockOf(id)).isZero();
    }

    @Test
    void concurrent_100_threads_multi_product_payment_never_oversells_or_deadlocks() throws Exception {
        String token = registerAndLoginAccessToken();
        long productA = createProduct(token, "limited-a", 1_000L, 20);
        long productB = createProduct(token, "limited-b", 2_000L, 20);

        int threads = 100;
        List<String> orderNumbers = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            long first = (i % 2 == 0) ? productA : productB;
            long second = (i % 2 == 0) ? productB : productA;
            orderNumbers.add(createOrder(token, new long[]{first, 1}, new long[]{second, 1}));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            String orderNumber = orderNumbers.get(i);
            pool.submit(() -> {
                try {
                    start.await();
                    int code = pay(token, "idem-" + UUID.randomUUID(), orderNumber, 3_000L)
                            .getResponse().getStatus();
                    if (code == 200) {
                        succeeded.incrementAndGet();
                    } else if (code == 400 || code == 409) {
                        rejected.incrementAndGet();
                    } else {
                        unexpected.incrementAndGet();
                    }
                } catch (Exception e) {
                    unexpected.incrementAndGet();
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, java.util.concurrent.TimeUnit.SECONDS)).isTrue();

        assertThat(unexpected.get()).isZero();
        assertThat(succeeded.get()).isEqualTo(20);
        assertThat(rejected.get()).isEqualTo(80);
        assertThat(stockOf(productA)).isZero();
        assertThat(stockOf(productB)).isZero();
    }

    private int stockOf(long productId) {
        return inventoryPort.getStocks(List.of(productId)).get(0).stock();
    }
}
