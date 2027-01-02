package com.solux31th.audiya.domain.trip.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// 귀가 중 위치 전송 (약 5초마다). accuracy는 OS가 주는 위치 정확도(미터)
public record TripLocationRequest(
        @NotNull(message = "REQUIRED")
        @DecimalMin(value = "-90", message = "INVALID_LATITUDE")
        @DecimalMax(value = "90", message = "INVALID_LATITUDE")
        BigDecimal latitude,

        @NotNull(message = "REQUIRED")
        @DecimalMin(value = "-180", message = "INVALID_LONGITUDE")
        @DecimalMax(value = "180", message = "INVALID_LONGITUDE")
        BigDecimal longitude,

        @PositiveOrZero(message = "INVALID_ACCURACY")
        Float accuracy,

        @NotNull(message = "REQUIRED")
        LocalDateTime recordedAt
) {
}
