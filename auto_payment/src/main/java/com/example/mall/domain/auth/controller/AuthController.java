package com.example.mall.domain.auth.controller;

import com.example.mall.domain.auth.dto.LoginRequest;
import com.example.mall.domain.auth.dto.RefreshRequest;
import com.example.mall.domain.auth.dto.SignupRequest;
import com.example.mall.domain.auth.dto.SignupResponse;
import com.example.mall.domain.auth.dto.TokenResponse;
import com.example.mall.domain.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String REFRESH_COOKIE = "refreshToken";
    static final String REFRESH_HEADER = "X-Refresh-Token";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return withRefreshCookie(authService.login(request));
    }

    /** 앱: 바디 또는 X-Refresh-Token 헤더, 웹: HttpOnly 쿠키. 모두 수용한다. */
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @RequestBody(required = false) RefreshRequest body,
            @RequestHeader(name = REFRESH_HEADER, required = false) String headerToken,
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookieToken) {
        String token = firstNonBlank(body == null ? null : body.refreshToken(), headerToken, cookieToken);
        return withRefreshCookie(authService.refresh(token));
    }

    private ResponseEntity<TokenResponse> withRefreshCookie(TokenResponse tokens) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, tokens.refreshToken())
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(authService.refreshTtlSeconds())
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(tokens);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
