package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

// AI 서버의 POST /internal/ai-calls/{id}/close 호출
// 실패하면 예외를 던진다. 호출하는 쪽(AiCallService)이 잡아서 통화 종료는 성공으로 처리한다
@Component
public class HttpAiServerClient implements AiServerClient {

    private static final String KEY_HEADER = "X-Internal-Key";

    private final RestClient restClient;
    private final String internalApiKey;

    // 귀가 종료 응답이 이 호출을 기다리므로 타임아웃을 짧게 둔다
    public HttpAiServerClient(@Value("${app.ai-call.server-url:http://localhost:8000}") String serverUrl,
                              @Value("${app.internal.api-key}") String internalApiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(serverUrl)
                .requestFactory(requestFactory)
                .build();
        this.internalApiKey = internalApiKey;
    }

    @Override
    public void requestClose(Long aiCallSessionId, AiCallEndReason reason) {
        restClient.post()
                .uri("/internal/ai-calls/{id}/close", aiCallSessionId)
                .header(KEY_HEADER, internalApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("reason", reason.name()))
                .retrieve()
                .toBodilessEntity();
    }
}
