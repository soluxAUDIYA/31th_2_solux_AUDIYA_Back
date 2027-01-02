package com.solux31th.audiya.domain.aicall.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record AiDetectionRequest(
        @NotBlank @Size(max = 95) String eventId,
        @NotNull Long tripId,
        @NotNull Long aiCallSessionId,
        @NotNull @Pattern(regexp = "SCREAM|KEYWORD_DANGER|KEYWORD_RELEASE") String eventType,
        @DecimalMin("0") @DecimalMax("1") BigDecimal score,
        @Size(max = 50) String modelVersion,
        @NotNull Instant detectedAt
) {
}
