package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiCallTicketProviderTest {

    private static final String TICKET_SECRET = "ticket-secret-ticket-secret-0123456789";
    private static final String JWT_SECRET = "jwt-secret-jwt-secret-jwt-secret-0123456789";

    @Test
    void 티켓_시크릿이_JWT_시크릿과_같으면_시작하지_않는다() {
        assertThatThrownBy(() -> new AiCallTicketProvider(properties(JWT_SECRET), JWT_SECRET))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void 티켓_시크릿이_32자_미만이면_시작하지_않는다() {
        assertThatThrownBy(() -> new AiCallTicketProvider(properties("short"), JWT_SECRET))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 티켓에_세션과_이번_통화에_허용된_시간을_담는다() {
        AiCallTicketProvider provider = new AiCallTicketProvider(properties(TICKET_SECRET), JWT_SECRET);

        String ticket = provider.createTicket(1L, 100L, 40);

        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(TICKET_SECRET.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(ticket).getPayload();
        assertThat(claims.getSubject()).isEqualTo("1");
        assertThat(claims.get("sid", Long.class)).isEqualTo(100L);
        assertThat(claims.get("maxDurationSeconds", Integer.class)).isEqualTo(40);
    }

    private AiCallProperties properties(String ticketSecret) {
        return new AiCallProperties("ws://ai", ticketSecret, 60, 300, 1800, "gpt-realtime", 1L);
    }
}
