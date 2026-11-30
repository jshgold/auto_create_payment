package com.example.mall.domain.auth.service;

import com.example.mall.domain.auth.dto.LoginRequest;
import com.example.mall.domain.auth.dto.SignupRequest;
import com.example.mall.domain.auth.dto.SignupResponse;
import com.example.mall.domain.auth.dto.TokenResponse;
import com.example.mall.domain.auth.entity.User;
import com.example.mall.domain.auth.repository.UserRepository;
import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;
import com.example.mall.global.security.IssuedRefreshToken;
import com.example.mall.global.security.JwtProvider;
import com.example.mall.global.security.RefreshClaims;
import java.time.Duration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final RefreshTokenStore refreshTokenStore;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtProvider jwtProvider, RefreshTokenStore refreshTokenStore) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.refreshTokenStore = refreshTokenStore;
    }

    public SignupResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw duplicateEmail();
        }
        try {
            User user = userRepository.save(new User(email, passwordEncoder.encode(request.password())));
            return new SignupResponse(user.getId(), user.getEmail());
        } catch (DataIntegrityViolationException e) {
            throw duplicateEmail();
        }
    }

    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email().trim().toLowerCase())
                .orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        return issue(user);
    }

    /** RTR: 매 재발급마다 신규 Refresh Token 발급, 이전 토큰 폐기, 재사용 감지 시 전체 로그아웃. */
    public TokenResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "refresh token is required");
        }
        RefreshClaims claims = jwtProvider.parseRefresh(refreshToken);
        if (!refreshTokenStore.consume(claims.userId(), claims.jti())) {
            refreshTokenStore.revokeAll(claims.userId());
            throw new BusinessException(ErrorCode.TOKEN_REUSE_DETECTED, "refresh token reuse detected");
        }
        User user = userRepository.findById(claims.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN, "unknown user"));
        return issue(user);
    }

    public long refreshTtlSeconds() {
        return jwtProvider.refreshTtlSeconds();
    }

    private TokenResponse issue(User user) {
        String access = jwtProvider.createAccessToken(user.getId(), user.getEmail());
        IssuedRefreshToken refresh = jwtProvider.createRefreshToken(user.getId());
        refreshTokenStore.register(user.getId(), refresh.jti(), Duration.ofSeconds(jwtProvider.refreshTtlSeconds()));
        return new TokenResponse(access, refresh.token(), "Bearer", jwtProvider.accessTtlSeconds());
    }

    private static BusinessException duplicateEmail() {
        return new BusinessException(ErrorCode.DUPLICATE_EMAIL, "email already registered");
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, "invalid email or password");
    }
}
