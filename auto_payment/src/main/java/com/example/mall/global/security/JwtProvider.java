package com.example.mall.global.security;

import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtProvider {

    private static final String TYPE_CLAIM = "type";
    private static final String ACCESS = "access";
    private static final String REFRESH = "refresh";
    private static final String EMAIL_CLAIM = "email";

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtProvider(JwtProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String createAccessToken(Long userId, String email) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(EMAIL_CLAIM, email)
                .claim(TYPE_CLAIM, ACCESS)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + properties.accessTtl().toMillis()))
                .signWith(key)
                .compact();
    }

    public IssuedRefreshToken createRefreshToken(Long userId) {
        Date now = new Date();
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .subject(String.valueOf(userId))
                .claim(TYPE_CLAIM, REFRESH)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + properties.refreshTtl().toMillis()))
                .signWith(key)
                .compact();
        return new IssuedRefreshToken(token, jti);
    }

    public UserPrincipal parseAccess(String token) {
        Claims claims = parse(token, ACCESS);
        return new UserPrincipal(Long.valueOf(claims.getSubject()), claims.get(EMAIL_CLAIM, String.class));
    }

    public RefreshClaims parseRefresh(String token) {
        Claims claims = parse(token, REFRESH);
        return new RefreshClaims(Long.valueOf(claims.getSubject()), claims.getId());
    }

    public long accessTtlSeconds() {
        return properties.accessTtl().toSeconds();
    }

    public long refreshTtlSeconds() {
        return properties.refreshTtl().toSeconds();
    }

    private Claims parse(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            if (!expectedType.equals(claims.get(TYPE_CLAIM, String.class))) {
                throw new BusinessException(ErrorCode.INVALID_TOKEN, "invalid token type");
            }
            return claims;
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN, "invalid or expired token");
        }
    }
}
