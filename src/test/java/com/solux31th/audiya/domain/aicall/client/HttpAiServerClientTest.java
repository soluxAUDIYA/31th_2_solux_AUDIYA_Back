package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

// 실제 AI 서버 대신 로컬 가짜 서버를 쓴다
class HttpAiServerClientTest {

    private HttpServer server;
    private HttpAiServerClient client;

    private int status = 200;
    private String method;
    private String path;
    private String key;
    private String body;
    private long delayMillis;
    private final CountDownLatch received = new CountDownLatch(1);

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            method = exchange.getRequestMethod();
            path = exchange.getRequestURI().getPath();
            key = exchange.getRequestHeaders().getFirst("X-Internal-Key");
            body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            received.countDown();
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        client = new HttpAiServerClient("http://127.0.0.1:" + server.getAddress().getPort(), "internal-key");
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        client.shutdown();
        server.stop(0);
    }

    @Test
    void 내부_키와_종료_사유를_보낸다() throws InterruptedException {
        client.requestClose(7L, AiCallEndReason.TRIP_END);
        client.shutdown();

        assertThat(method).isEqualTo("POST");
        assertThat(path).isEqualTo("/internal/ai-calls/7/close");
        assertThat(key).isEqualTo("internal-key");
        assertThat(body).isEqualTo("{\"reason\":\"TRIP_END\"}");
    }

    @Test
    void AI_서버가_늦어도_호출한_쪽은_기다리지_않는다() throws InterruptedException {
        delayMillis = 2000;
        long started = System.nanoTime();

        client.requestClose(7L, AiCallEndReason.TRIP_END);

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(1));
        assertThat(received.await(2, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void 오류_응답에도_예외를_던지지_않는다() throws InterruptedException {
        status = 401;

        assertThatCode(() -> client.requestClose(7L, AiCallEndReason.USER_END)).doesNotThrowAnyException();
        // 남은 작업이 끝날 때까지 기다려 401 응답까지 처리되게 한다
        client.shutdown();

        assertThat(received.getCount()).isZero();
    }

    @Test
    void 서버가_꺼져_있어도_예외를_던지지_않는다() {
        server.stop(0);

        assertThatCode(() -> client.requestClose(7L, AiCallEndReason.USER_END)).doesNotThrowAnyException();
    }
}
