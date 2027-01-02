package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// AI 서버의 POST /internal/ai-calls/{id}/close 호출
// 커밋 뒤 콜백에서 불리는데 그때는 DB 커넥션이 아직 반환되지 않았으므로, 별도 스레드에서 보내고 바로 돌아간다
// 실패해도 통화 종료는 성공이므로 로그만 남긴다
@Slf4j
@Component
public class HttpAiServerClient implements AiServerClient {

    private static final String KEY_HEADER = "X-Internal-Key";

    private final RestClient restClient;
    private final String internalApiKey;
    // AI 서버가 멈춰도 스레드와 대기 요청이 끝없이 늘지 않게 크기를 제한한다
    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(100));

    // 대기 요청이 밀리지 않게 타임아웃을 짧게 둔다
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
        executor.allowCoreThreadTimeOut(true);
    }

    @Override
    public void requestClose(Long aiCallSessionId, AiCallEndReason reason) {
        try {
            executor.execute(() -> send(aiCallSessionId, reason));
        } catch (RejectedExecutionException e) {
            log.warn("AI 서버 종료 요청이 밀려 보내지 못했습니다. aiCallSessionId={}", aiCallSessionId);
        }
    }

    private void send(Long aiCallSessionId, AiCallEndReason reason) {
        try {
            restClient.post()
                    .uri("/internal/ai-calls/{id}/close", aiCallSessionId)
                    .header(KEY_HEADER, internalApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("reason", reason.name()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("AI 서버 종료 요청에 실패했습니다. aiCallSessionId={}", aiCallSessionId, e);
        }
    }

    // 서버를 끌 때 남은 요청을 마저 보낸다
    @PreDestroy
    void shutdown() throws InterruptedException {
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);
    }
}
