package com.solux31th.audiya.global.sms;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 실제 솔라피 대신 로컬 가짜 서버를 쓴다
class SolapiSmsSenderTest {

    private HttpServer server;
    private SolapiSmsSender sender;

    private int status = 200;
    private String responseBody = "";
    private long delayMillis;
    private String authorization;
    private String requestBody;
    private String path;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path = exchange.getRequestURI().getPath();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        sender = new SolapiSmsSender("http://127.0.0.1:" + server.getAddress().getPort(),
                "key", "secret", "010-0000-0000", Duration.ofMillis(500));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void 접수되면_업체_메시지_ID를_돌려준다() {
        responseBody = """
                {"groupInfo":{"groupId":"G1"},"failedMessageList":[],
                 "messageList":[{"messageId":"M1","statusCode":"2000","statusMessage":"정상 접수"}]}
                """;

        SmsSendResult result = sender.send("01011112222", "테스트 문자");

        assertThat(result.success()).isTrue();
        assertThat(result.providerMessageId()).isEqualTo("M1");
        assertThat(path).isEqualTo("/messages/v4/send-many/detail");
        assertThat(requestBody).contains("\"to\":\"01011112222\"", "\"from\":\"01000000000\"", "테스트 문자");
        Matcher header = Pattern
                .compile("HMAC-SHA256 apiKey=key, date=(\\S+), salt=([0-9a-f]{32}), signature=([0-9a-f]{64})")
                .matcher(authorization);
        assertThat(header.matches()).isTrue();
        assertThat(header.group(3)).isEqualTo(SolapiSmsSender.sign("secret", header.group(1) + header.group(2)));
    }

    @Test
    void 접수_거절은_업체_코드로_실패한다() {
        responseBody = """
                {"failedMessageList":[{"statusCode":"3040","statusMessage":"등록되지 않은 발신번호입니다."}],"messageList":[]}
                """;

        SmsSendResult result = sender.send("01011112222", "테스트");

        assertThat(result.success()).isFalse();
        assertThat(result.errorCode()).isEqualTo("3040");
    }

    @Test
    void 인증_오류는_실패_결과가_된다() {
        status = 403;
        responseBody = "{\"errorCode\":\"SignatureDoesNotMatch\"}";

        assertThat(sender.send("01011112222", "테스트").errorCode()).isEqualTo("HTTP_403");
    }

    @Test
    void 응답이_늦으면_실패_결과가_된다() {
        // 시간 초과 설정이 없으면 성공하는 응답을 늦게 보낸다
        responseBody = """
                {"messageList":[{"messageId":"M1","statusCode":"2000"}]}
                """;
        delayMillis = 1500;

        assertThat(sender.send("01011112222", "테스트").errorCode()).isEqualTo("PROVIDER_ERROR");
    }

    @Test
    void 키가_없으면_시작하지_않는다() {
        assertThatThrownBy(() -> new SolapiSmsSender("http://127.0.0.1", "", "secret", "010", Duration.ofSeconds(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SOLAPI_API_KEY");
    }
}
