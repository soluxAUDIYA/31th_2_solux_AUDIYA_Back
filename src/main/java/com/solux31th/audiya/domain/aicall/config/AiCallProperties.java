package com.solux31th.audiya.domain.aicall.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// AI 통화 설정값 (application.yaml의 app.ai-call)
@ConfigurationProperties(prefix = "app.ai-call")
public record AiCallProperties(
        String wsBaseUrl,
        String ticketSecret,
        long ticketTtlSeconds,
        int maxDurationSeconds,
        long monthlyLimitSeconds,
        String realtimeModel,
        Long defaultPersonaId
) {
}