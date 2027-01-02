package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 AI 서버 대신 로컬 가짜 서버를 쓴다
class HttpAiServerClientTest {

    private HttpServer server;
    private HttpAiServerClient client;

    private int status = 200;
    private String method;
    private String path;
    private String key;
    private String body;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            method = exchange.getRequestMethod();
            path = exchange.getRequestURI().getPath();
            key = exchange.getRequestHeaders().getFirst("X-Internal-Key");
            body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        client = new HttpAiServerClient("http://127.0.0.1:" + server.getAddress().getPort(), "internal-key");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void 내부_키와_종료_사유를_보낸다() {
        client.requestClose(7L, AiCallEndReason.TRIP_END);

        assertThat(method).isEqualTo("POST");
        assertThat(path).isEqualTo("/internal/ai-calls/7/close");
        assertThat(key).isEqualTo("internal-key");
        assertThat(body).isEqualTo("{\"reason\":\"TRIP_END\"}");
    }

    @Test
    void 오류_응답이면_키가_없는_예외를_던진다() {
        status = 401;

        assertThatThrownBy(() -> client.requestClose(7L, AiCallEndReason.USER_END))
                .isInstanceOf(RestClientException.class)
                .hasMessageNotContaining("internal-key");
    }

    @Test
    void 서버가_꺼져_있으면_예외를_던진다() {
        server.stop(0);

        assertThatThrownBy(() -> client.requestClose(7L, AiCallEndReason.USER_END))
                .isInstanceOf(RestClientException.class);
    }
}
