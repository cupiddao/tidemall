package com.tidemall.common.security;

import com.tidemall.common.core.BizException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Stateless access tokens. Refresh tokens are opaque and stored hashed by the identity module.
 */
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final JwtProperties properties;

    public JwtService(JwtProperties properties) {
        String secret = properties.getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("tidemall.security.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.properties = properties;
    }

    public String issueAccessToken(String userId, String wallet, List<String> roles, String merchantId) {
        Instant now = Instant.now();
        JwtBuilder builder = Jwts.builder()
                .subject(userId)
                .issuer(properties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(properties.getAccessTtl())))
                .id(UUID.randomUUID().toString())
                .claim("roles", roles);
        if (wallet != null) {
            builder.claim("wallet", wallet);
        }
        if (merchantId != null) {
            builder.claim("merchantId", merchantId);
        }
        return builder.signWith(key).compact();
    }

    public JwtPrincipal parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.getIssuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            @SuppressWarnings("unchecked")
            List<String> roles = claims.get("roles", List.class);
            return new JwtPrincipal(
                    claims.getSubject(),
                    claims.get("wallet", String.class),
                    roles == null ? List.of() : List.copyOf(roles),
                    claims.get("merchantId", String.class));
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BizException(SecurityErrorCode.TOKEN_INVALID, "invalid or expired access token");
        }
    }

    public long accessTtlSeconds() {
        return properties.getAccessTtl().toSeconds();
    }

    public record JwtPrincipal(String userId, String wallet, List<String> roles, String merchantId) {
    }
}
