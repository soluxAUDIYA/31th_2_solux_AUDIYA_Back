package com.solux31th.audiya.global.sms;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

// 솔라피로 실제 문자를 보낸다 (app.sms.provider=solapi).
// 90바이트(한글 45자)를 넘으면 솔라피가 장문(LMS)으로 바꿔 보낸다.
// 요청과 응답에는 본문과 전화번호가 들어 있으므로 로그에는 상태 코드만 남긴다.
@Slf4j
@Component
@ConditionalOnProperty(name = "app.sms.provider", havingValue = "solapi")
public class SolapiSmsSender implements SmsSender {

    private static final String SEND_PATH = "/messages/v4/send-many/detail";
    private static final String ACCEPTED = "2000";
    private static final String FAIL_MESSAGE = "문자 발송 요청이 실패했습니다.";

    private final RestClient restClient;
    private final String apiKey;
    private final String apiSecret;
    private final String from;
    private final SecureRandom random = new SecureRandom();

    public SolapiSmsSender(@Value("${app.sms.solapi.base-url:https://api.solapi.com}") String baseUrl,
                           @Value("${app.sms.solapi.api-key:}") String apiKey,
                           @Value("${app.sms.solapi.api-secret:}") String apiSecret,
                           @Value("${app.sms.solapi.from:}") String from,
                           @Value("${app.sms.solapi.timeout:5s}") Duration timeout) {
        this.apiKey = required(apiKey, "SOLAPI_API_KEY");
        this.apiSecret = required(apiSecret, "SOLAPI_API_SECRET");
        this.from = required(from, "SOLAPI_SENDER").replace("-", "");

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    private static String required(String value, String name) {
        if (value.isBlank() || value.startsWith("${")) {
            throw new IllegalStateException("환경변수 " + name + "를 설정해 주세요.");
        }
        return value.trim();
    }

    @Override
    public String providerName() {
        return "SOLAPI";
    }

    @Override
    public SmsSendResult send(String to, String content) {
        Map<String, Object> body = Map.of(
                "messages", List.of(Map.of("to", to, "from", from, "text", content)),
                "showMessageList", true);
        try {
            Response response = restClient.post()
                    .uri(SEND_PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Response.class);
            return toResult(response);
        } catch (RestClientResponseException e) {
            // 예외 메시지에는 응답 본문이 들어 있어 남기지 않는다
            return fail("HTTP_" + e.getStatusCode().value());
        } catch (RestClientException e) {
            // 시간 초과는 업체가 이미 접수했을 수도 있다
            return fail("PROVIDER_ERROR");
        }
    }

    private SmsSendResult toResult(Response response) {
        if (response == null) {
            return fail("INVALID_RESPONSE");
        }
        if (response.failedMessageList() != null && !response.failedMessageList().isEmpty()) {
            return fail(response.failedMessageList().get(0).statusCode());
        }
        if (response.messageList() == null || response.messageList().isEmpty()) {
            return fail("INVALID_RESPONSE");
        }
        Message message = response.messageList().get(0);
        if (!ACCEPTED.equals(message.statusCode())) {
            return fail(message.statusCode());
        }
        return SmsSendResult.success(message.messageId());
    }

    private SmsSendResult fail(String code) {
        log.warn("솔라피 발송 실패: code={}", code);
        return SmsSendResult.fail(code, FAIL_MESSAGE);
    }

    // HMAC-SHA256(secret, date + salt)를 16진수로 넣는다
    private String authorization() {
        String date = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        byte[] saltBytes = new byte[16];
        random.nextBytes(saltBytes);
        String salt = HexFormat.of().formatHex(saltBytes);
        return "HMAC-SHA256 apiKey=" + apiKey + ", date=" + date + ", salt=" + salt
                + ", signature=" + sign(apiSecret, date + salt);
    }

    static String sign(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256을 사용할 수 없습니다.", e);
        }
    }

    record Response(List<Message> messageList, List<Message> failedMessageList) {}

    record Message(String messageId, String statusCode) {}
}
