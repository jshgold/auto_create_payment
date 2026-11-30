package com.example.mall.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Testcontainers(PostgreSQL 16 + Redis 7) 기반 통합 테스트 공통 베이스. */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestBase {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("mall.redis.address", () -> "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
    }

    @Autowired
    protected MockMvc mockMvc;

    protected static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    protected static String json(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path).toString();
    }

    protected MvcResult signup(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
    }

    protected MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    protected long createProduct(String accessToken, String name, long price, int stock) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"price\":" + price + ",\"stock\":" + stock + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return Long.parseLong(json(result, "$.id"));
    }

    /** items: {productId, quantity} 쌍. 주문번호를 반환한다. */
    protected String createOrder(String accessToken, long[]... items) throws Exception {
        StringBuilder body = new StringBuilder("{\"items\":[");
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                body.append(',');
            }
            body.append("{\"productId\":").append(items[i][0]).append(",\"quantity\":").append(items[i][1]).append('}');
        }
        body.append("]}");
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result, "$.orderNumber");
    }

    protected MvcResult pay(String accessToken, String idempotencyKey, String orderNumber, long amount) throws Exception {
        return mockMvc.perform(post("/api/payments")
                        .header("Authorization", "Bearer " + accessToken)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"" + orderNumber + "\",\"amount\":" + amount + "}"))
                .andReturn();
    }

    protected String orderStatus(String accessToken, String orderNumber) throws Exception {
        return json(mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/orders/" + orderNumber).header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk()).andReturn(), "$.status");
    }

    protected int productStock(String accessToken, long productId) throws Exception {
        return Integer.parseInt(json(mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/products/" + productId).header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk()).andReturn(), "$.stock"));
    }

    /** 신규 유저를 가입시키고 Access Token을 반환한다. */
    protected String registerAndLoginAccessToken() throws Exception {
        String email = uniqueEmail();
        signup(email, "password-1234");
        String token = json(login(email, "password-1234"), "$.accessToken");
        Assertions.assertFalse(token.isBlank());
        return token;
    }
}
