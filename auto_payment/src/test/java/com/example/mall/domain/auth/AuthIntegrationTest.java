package com.example.mall.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.mall.global.security.JwtProperties;
import com.example.mall.global.security.JwtProvider;
import com.example.mall.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class AuthIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "password-1234";

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void signup_rejects_duplicate_email() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    void signup_validates_input() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_returns_tokens_and_secure_refresh_cookie() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        MvcResult result = login(email, PASSWORD);

        assertThat(json(result, "$.accessToken")).isNotBlank();
        assertThat(json(result, "$.refreshToken")).isNotBlank();
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("refreshToken=", "HttpOnly", "Secure", "SameSite=Strict");
    }

    @Test
    void login_rejects_wrong_password() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void protected_endpoint_requires_valid_bearer_token() throws Exception {
        mockMvc.perform(get("/api/probe")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/probe").header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                .andExpect(status().isUnauthorized());

        String access = registerAndLoginAccessToken();
        int status = mockMvc.perform(get("/api/probe").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
                .andReturn().getResponse().getStatus();
        assertThat(status).isNotEqualTo(401);
    }

    @Test
    void refresh_via_body_rotates_tokens() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        String first = json(login(email, PASSWORD), "$.refreshToken");

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + first + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(json(refreshed, "$.refreshToken")).isNotEqualTo(first);
        assertThat(json(refreshed, "$.accessToken")).isNotBlank();
        assertThat(refreshed.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("HttpOnly", "SameSite=Strict");
    }

    @Test
    void refresh_via_header_is_accepted() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        String first = json(login(email, PASSWORD), "$.refreshToken");

        mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    void refresh_via_cookie_is_accepted() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        String first = json(login(email, PASSWORD), "$.refreshToken");

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refreshToken", first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    void reused_refresh_token_revokes_every_token_of_the_user() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        String first = json(login(email, PASSWORD), "$.refreshToken");

        MvcResult rotated = mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", first))
                .andExpect(status().isOk())
                .andReturn();
        String second = json(rotated, "$.refreshToken");

        mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", first))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_REUSE_DETECTED"));

        mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", second))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_rejects_invalid_and_wrong_type_tokens() throws Exception {
        mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", "garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        String access = registerAndLoginAccessToken();
        mockMvc.perform(post("/api/auth/refresh").header("X-Refresh-Token", access))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void order_and_payment_endpoints_reject_expired_and_tampered_tokens() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        MvcResult loginResult = login(email, PASSWORD);
        String validAccess = json(loginResult, "$.accessToken");
        String refreshToken = json(loginResult, "$.refreshToken");

        JwtProvider expiredProvider = new JwtProvider(
                new JwtProperties(jwtProperties.secret(), Duration.ofSeconds(-10), jwtProperties.refreshTtl()));
        String expiredAccess = expiredProvider.createAccessToken(1L, email);

        JwtProvider forgedProvider = new JwtProvider(
                new JwtProperties("forged-secret-key-must-be-at-least-32-bytes!", Duration.ofMinutes(15), jwtProperties.refreshTtl()));
        String forgedAccess = forgedProvider.createAccessToken(1L, email);

        String tamperedSignature = validAccess.substring(0, validAccess.lastIndexOf('.') + 1) + "tampered";

        for (String invalidToken : List.of(expiredAccess, forgedAccess, tamperedSignature, refreshToken)) {
            mockMvc.perform(post("/api/orders")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + invalidToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"items\":[{\"productId\":1,\"quantity\":1}]}"))
                    .andExpect(status().isUnauthorized());

            mockMvc.perform(post("/api/payments")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + invalidToken)
                            .header("Idempotency-Key", "auth-check-key")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"orderNumber\":\"order-1\",\"amount\":1000}"))
                    .andExpect(status().isUnauthorized());
        }
    }
}
