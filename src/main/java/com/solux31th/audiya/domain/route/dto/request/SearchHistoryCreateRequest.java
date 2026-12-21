package com.solux31th.audiya.domain.route.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// 최근 검색 저장 요청. 검색어만 필수이고, 장소를 선택했으면 장소 정보를 함께 보낸다
public record SearchHistoryCreateRequest(
        @NotBlank(message = "REQUIRED")
        @Size(max = 100, message = "TOO_LONG")
        String keyword,

        @Size(max = 100, message = "TOO_LONG")
        String placeName,

        @Size(max = 255, message = "TOO_LONG")
        String address,

        @DecimalMin(value = "-90", message = "INVALID_LATITUDE")
        @DecimalMax(value = "90", message = "INVALID_LATITUDE")
        BigDecimal latitude,

        @DecimalMin(value = "-180", message = "INVALID_LONGITUDE")
        @DecimalMax(value = "180", message = "INVALID_LONGITUDE")
        BigDecimal longitude
) {
}
