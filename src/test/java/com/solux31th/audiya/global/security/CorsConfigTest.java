package com.solux31th.audiya.global.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    private static final String FRONT = "http://localhost:5173";

    private final CorsFilter filter = new CorsFilter(SecurityConfig.corsConfigurationSource(List.of(FRONT)));

    private MockHttpServletResponse preflight(String path, String origin) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", path);
        request.addHeader("Origin", origin);
        request.addHeader("Access-Control-Request-Method", "POST");
        request.addHeader("Access-Control-Request-Headers", "authorization,content-type,idempotency-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void 허용한_출처의_preflight는_통과하고_쿠키를_허용한다() throws Exception {
        MockHttpServletResponse response = preflight("/trips", FRONT);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo(FRONT);
        assertThat(response.getHeader("Access-Control-Allow-Credentials")).isEqualTo("true");
    }

    @Test
    void 다른_출처는_거절한다() throws Exception {
        MockHttpServletResponse response = preflight("/trips", "http://evil.example.com");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getHeader("Access-Control-Allow-Origin")).isNull();
    }

    @Test
    void 내부_API는_허용한_출처도_거절한다() throws Exception {
        assertThat(preflight("/internal/ai-calls/1/complete", FRONT).getStatus()).isEqualTo(403);
    }
}
