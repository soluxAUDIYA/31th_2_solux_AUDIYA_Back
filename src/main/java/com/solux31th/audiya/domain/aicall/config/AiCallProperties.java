package com.solux31th.audiya.domain.aicall.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// AI 통화 설정값 (application.yaml의 app.ai-call)
@Validated
@ConfigurationProperties(prefix = "app.ai-call")
public record AiCallProperties(
        String wsBaseUrl,
        String ticketSecret,
        long ticketTtlSeconds,
        @Min(1) int maxDurationSeconds,
        long monthlyLimitSeconds,
        String realtimeModel,
        Long defaultPersonaId
) {
}