package com.solux31th.audiya.global.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

// access 토큰(JWT) 생성과 검증. 클레임은 sub=userId, ver=발급 당시 비밀번호 버전을 사용한다.
// 시크릿은 환경변수 JWT_SECRET(32자 이상)으로 주입한다.
@Component
public class JwtProvider {

    private static final String CLAIM_VERSION = "ver";

    // 토큰에서 꺼낸 userId와 발급 당시 비밀번호 버전
    public record AccessClaims(Long userId, long credentialVersion) {
    }

    private final SecretKey key;
    private final long accessTokenTtlSeconds;

    public JwtProvider(@Value("${app.jwt.secret}") String secret,
                       @Value("${app.jwt.access-token-ttl-seconds:1800}") long accessTokenTtlSeconds) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public String createAccessToken(Long userId, long credentialVersion) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_VERSION, credentialVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTokenTtlSeconds * 1000))
                .signWith(key)
                .compact();
    }

    // 유효한 토큰이면 userId와 버전, 위조되었거나 만료되었으면 빈 값
    // ver가 없는 토큰(이 기능 이전에 발급)은 버전 0으로 본다. 비밀번호를 한 번이라도 바꾼 계정에서는 거절된다
    public Optional<AccessClaims> parse(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Number version = claims.get(CLAIM_VERSION, Number.class);
            return Optional.of(new AccessClaims(Long.valueOf(claims.getSubject()),
                    version == null ? 0L : version.longValue()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}