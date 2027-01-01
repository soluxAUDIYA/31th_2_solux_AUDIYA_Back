package com.solux31th.audiya.domain.aicall.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

public record AiCallCompleteRequest(
        @NotBlank(message = "END_REASON_INVALID")
        @Pattern(regexp = "USER_END|TIME_LIMIT|TRIP_END|DISCONNECTED|ERROR", message = "END_REASON_INVALID")
        String endReason,

        @NotNull(message = "TOKEN_USAGE_INVALID")
        @PositiveOrZero(message = "TOKEN_USAGE_INVALID")
        Long audioInputTokens,

        @NotNull(message = "TOKEN_USAGE_INVALID")
        @PositiveOrZero(message = "TOKEN_USAGE_INVALID")
        Long audioOutputTokens,

        @NotNull(message = "TOKEN_USAGE_INVALID")
        @PositiveOrZero(message = "TOKEN_USAGE_INVALID")
        Long textInputTokens,

        @NotNull(message = "TOKEN_USAGE_INVALID")
        @PositiveOrZero(message = "TOKEN_USAGE_INVALID")
        Long textOutputTokens
) {
}
