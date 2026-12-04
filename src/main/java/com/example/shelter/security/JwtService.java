package com.example.shelter.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessSeconds;
    private final long refreshSeconds;

    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.access-expiration-seconds}") long accessSeconds,
                      @Value("${jwt.refresh-expiration-seconds}") long refreshSeconds) {
        byte[] bytes = Decoders.BASE64.decode(secret);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET должен содержать хотя бы 32 байта");
        if (accessSeconds <= 0 || refreshSeconds <= 0) throw new IllegalArgumentException("Неверный срок токенов");
        this.key = Keys.hmacShaKeyFor(bytes);
        this.accessSeconds = accessSeconds;
        this.refreshSeconds = refreshSeconds;
    }

    public String makeAccess(String username, Instant now) {
        return makeToken(username, "access", now, now.plusSeconds(accessSeconds));
    }

    public String makeRefresh(String username, Instant now) {
        return makeToken(username, "refresh", now, now.plusSeconds(refreshSeconds));
    }

    public Instant accessExpiry(Instant now) { return now.plusSeconds(accessSeconds); }
    public Instant refreshExpiry(Instant now) { return now.plusSeconds(refreshSeconds); }

    private String makeToken(String username, String type, Instant now, Instant expiry) {
        return Jwts.builder()
                .subject(username)
                .id(UUID.randomUUID().toString())
                .claim("type", type)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public Claims verify(String token, String expectedType) {
        try {
            Jws<Claims> signed = Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
            Claims claims = signed.getPayload();
            if (!"HS256".equals(signed.getHeader().getAlgorithm())
                    || !expectedType.equals(claims.get("type", String.class))
                    || claims.getSubject() == null || claims.getSubject().isBlank()
                    || claims.getId() == null || claims.getId().isBlank()
                    || claims.getIssuedAt() == null || claims.getExpiration() == null
                    || !claims.getExpiration().toInstant().isAfter(Instant.now())) {
                throw new IllegalArgumentException("Неверные данные токена");
            }
            return claims;
        } catch (JwtException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Недействительный или просроченный токен");
        }
    }
}
