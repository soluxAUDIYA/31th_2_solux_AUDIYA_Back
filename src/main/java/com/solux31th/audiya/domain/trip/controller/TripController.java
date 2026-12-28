package com.solux31th.audiya.domain.trip.controller;

import com.solux31th.audiya.domain.trip.dto.request.TripCreateRequest;
import com.solux31th.audiya.domain.trip.dto.request.TripEndRequest;
import com.solux31th.audiya.domain.trip.dto.response.CurrentTripResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripCreateResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripDetailResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripEndResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripListResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripStartResponse;
import com.solux31th.audiya.domain.trip.service.TripService;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// /trips/**는 SecurityConfig에서 authenticated()라서 userId는 항상 토큰의 사용자 ID다.
@RestController
@RequestMapping("/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;

    @PostMapping
    public ResponseEntity<ApiResponse<TripCreateResponse>> createTrip(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody TripCreateRequest request) {
        TripCreateResponse data = tripService.createTrip(userId, request);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @GetMapping("/current")
    public ApiResponse<CurrentTripResponse> getCurrentTrip(
            @AuthenticationPrincipal Long userId) {
        return ApiResponse.ok(tripService.getCurrentTrip(userId));
    }

    @PostMapping("/{tripId}/start")
    public ApiResponse<TripStartResponse> startTrip(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long tripId) {
        return ApiResponse.ok(tripService.startTrip(userId, tripId));
    }

    @PostMapping("/{tripId}/end")
    public ApiResponse<TripEndResponse> endTrip(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long tripId,
            @Valid @RequestBody TripEndRequest request) {
        return ApiResponse.ok(tripService.endTrip(userId, tripId, request));
    }

    @GetMapping
    public ApiResponse<TripListResponse> getTrips(
            @AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "INVALID_PAGE") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "INVALID_SIZE")
            @Max(value = 50, message = "INVALID_SIZE") int size) {
        return ApiResponse.ok(tripService.getTrips(userId, page, size));
    }

    @GetMapping("/{tripId}")
    public ApiResponse<TripDetailResponse> getTrip(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long tripId) {
        return ApiResponse.ok(tripService.getTrip(userId, tripId));
    }
}
