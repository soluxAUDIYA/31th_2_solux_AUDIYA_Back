package com.solux31th.audiya.domain.aicall.dto.request;

import jakarta.validation.constraints.NotNull;

// AI 통화 시작 요청
public record AiCallStartRequest(
        @NotNull(message = "TRIP_ID_REQUIRED")
        Long tripId
) {
}
