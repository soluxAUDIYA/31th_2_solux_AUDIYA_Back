package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.response.RouteCandidatesResponse;
import com.solux31th.audiya.domain.route.dto.response.RouteSelectResponse;
import com.solux31th.audiya.domain.route.service.RouteService;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/trips/{tripId}/routes")
@RequiredArgsConstructor
public class RouteController {

    private final RouteService routeService;

    // 귀가의 출발지·목적지로 후보 경로를 탐색한다. 다시 호출하면 이전 후보를 지우고 새로 만든다
    @PostMapping
    public ResponseEntity<ApiResponse<RouteCandidatesResponse>> createCandidates(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long tripId) {
        RouteCandidatesResponse data =
                routeService.createCandidates(userId, tripId);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @PatchMapping("/{routeId}/select")
    public ApiResponse<RouteSelectResponse> selectRoute(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long tripId,
            @PathVariable Long routeId) {
        return ApiResponse.ok(routeService.selectRoute(userId, tripId, routeId));
    }
}
