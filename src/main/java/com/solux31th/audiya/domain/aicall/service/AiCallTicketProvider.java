package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

// 앱이 AI 서버(FastAPI)에 접속할 때 쓰는 통화 티켓(JWT) 발급. 검증과 재사용 방지(jti)는 FastAPI가 한다
// 시크릿을 FastAPI와 공유하므로 access 토큰의 JWT_SECRET과 반드시 다른 값을 쓴다 (같으면 FastAPI가 access 토큰을 만들 수 있다)
@Component
public class AiCallTicketProvider {

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long ttlSeconds;

    public AiCallTicketProvider(AiCallProperties properties, @Value("${app.jwt.secret}") String jwtSecret) {
        String secret = properties.ticketSecret();
        // 환경변수가 없으면 값이 치환되지 않은 채로 들어오므로, 이 경우도 시작할 때 막는다
        if (secret == null || secret.startsWith("${")
                || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("환경변수 AI_CALL_TICKET_SECRET을 32자 이상으로 설정해 주세요.");
        }
        // 주석 안내만으로는 같은 값을 넣는 실수를 막을 수 없으므로 시작할 때 확인한다
        if (secret.equals(jwtSecret)) {
            throw new IllegalStateException("AI_CALL_TICKET_SECRET은 JWT_SECRET과 다른 값으로 설정해 주세요.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.ttlSeconds = properties.ticketTtlSeconds();
    }

    // maxDurationSeconds: 이번 통화에 쓸 수 있는 시간. AI 서버가 이 시간이 지나면 통화를 끊는다
    public String createTicket(Long userId, Long aiCallSessionId, int maxDurationSeconds) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("sid", aiCallSessionId)
                .claim("maxDurationSeconds", maxDurationSeconds)
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlSeconds * 1000))
                // 키 길이에 따라 알고리즘이 바뀌지 않도록 HS256으로 고정한다
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public long getTtlSeconds() {
        return ttlSeconds;
    }
}
