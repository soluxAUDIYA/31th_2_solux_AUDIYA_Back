package com.solux31th.audiya.domain.route.dto.request;

import com.solux31th.audiya.domain.route.entity.PlaceType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// 저장 장소 수정 요청 (PATCH). 바꿀 필드만 보낸다
public record UserPlaceUpdateRequest(
        PlaceType placeType,

        // 공백만 있는 이름은 서비스에서 INVALID_PLACE_NAME으로 막는다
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
