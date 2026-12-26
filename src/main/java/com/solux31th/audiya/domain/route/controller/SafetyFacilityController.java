package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.response.SafetyFacilityListResponse;
import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.service.SafetyFacilityService;
import com.solux31th.audiya.domain.trip.support.RequestUserResolver;
import com.solux31th.audiya.global.response.ApiResponse;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/safety-facilities")
@RequiredArgsConstructor
public class SafetyFacilityController {

    private final SafetyFacilityService safetyFacilityService;
    private final RequestUserResolver userResolver;

    // radius 기본 300m, 최대 500m(줌아웃). 300m 안은 하나씩, 그 바깥은 clusters로 묶어서 내려준다.
    // type을 생략하면 CCTV·가로등 모두
    @GetMapping
    public ApiResponse<SafetyFacilityListResponse> getNearby(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @RequestParam @DecimalMin(value = "-90", message = "INVALID_LATITUDE")
            @DecimalMax(value = "90", message = "INVALID_LATITUDE") BigDecimal lat,
            @RequestParam @DecimalMin(value = "-180", message = "INVALID_LONGITUDE")
            @DecimalMax(value = "180", message = "INVALID_LONGITUDE") BigDecimal lng,
            @RequestParam(defaultValue = "300") @Min(value = 10, message = "INVALID_RADIUS")
            @Max(value = 500, message = "INVALID_RADIUS") int radius,
            @RequestParam(required = false) FacilityType type) {
        userResolver.resolve(principalUserId, testUserId);
        return ApiResponse.ok(safetyFacilityService.getNearby(lat, lng, radius, type));
    }
}
