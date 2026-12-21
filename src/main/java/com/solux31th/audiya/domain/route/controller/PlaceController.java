package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.response.PlaceSearchResponse;
import com.solux31th.audiya.domain.route.service.PlaceSearchService;
import com.solux31th.audiya.domain.trip.support.RequestUserResolver;
import com.solux31th.audiya.global.response.ApiResponse;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/places")
@RequiredArgsConstructor
public class PlaceController {

    private final PlaceSearchService placeSearchService;
    private final RequestUserResolver userResolver;

    // 결과는 TMAP 정확도순. lat, lng를 함께 보내면 현재 위치에서 각 장소까지의 distance(미터)를 채운다
    @GetMapping("/search")
    public ApiResponse<PlaceSearchResponse> search(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @RequestParam @NotBlank(message = "REQUIRED") @Size(max = 100, message = "TOO_LONG") String keyword,
            @RequestParam(required = false) @DecimalMin(value = "-90", message = "INVALID_LATITUDE")
            @DecimalMax(value = "90", message = "INVALID_LATITUDE") BigDecimal lat,
            @RequestParam(required = false) @DecimalMin(value = "-180", message = "INVALID_LONGITUDE")
            @DecimalMax(value = "180", message = "INVALID_LONGITUDE") BigDecimal lng) {
        userResolver.resolve(principalUserId, testUserId);
        return ApiResponse.ok(placeSearchService.search(keyword, lat, lng));
    }
}
