package com.solux31th.audiya.domain.route.dto.request;

import com.solux31th.audiya.domain.route.entity.PlaceType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// 저장 장소 등록 요청. placeType: HOME | WORK | ETC
public record UserPlaceCreateRequest(
        @NotNull(message = "REQUIRED")
        PlaceType placeType,

        @NotBlank(message = "REQUIRED")
        @Size(max = 100, message = "TOO_LONG")
        String placeName,

        @Size(max = 255, message = "TOO_LONG")
        String address,

        @NotNull(message = "REQUIRED")
        @DecimalMin(value = "-90", message = "INVALID_LATITUDE")
        @DecimalMax(value = "90", message = "INVALID_LATITUDE")
        BigDecimal latitude,

        @NotNull(message = "REQUIRED")
        @DecimalMin(value = "-180", message = "INVALID_LONGITUDE")
        @DecimalMax(value = "180", message = "INVALID_LONGITUDE")
        BigDecimal longitude
) {
}
