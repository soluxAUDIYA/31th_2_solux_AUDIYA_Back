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
import com.solux31th.audiya.domain.trip.support.RequestUserResolver;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;
    private final RequestUserResolver userResolver;

    @PostMapping
    public ResponseEntity<ApiResponse<TripCreateResponse>> createTrip(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @Valid @RequestBody TripCreateRequest request) {
        TripCreateResponse data = tripService.createTrip(userResolver.resolve(principalUserId, testUserId), request);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @GetMapping("/current")
    public ApiResponse<CurrentTripResponse> getCurrentTrip(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId) {
        return ApiResponse.ok(tripService.getCurrentTrip(userResolver.resolve(principalUserId, testUserId)));
    }

    @PostMapping("/{tripId}/start")
    public ApiResponse<TripStartResponse> startTrip(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long tripId) {
        return ApiResponse.ok(tripService.startTrip(userResolver.resolve(principalUserId, testUserId), tripId));
    }

    @PostMapping("/{tripId}/end")
    public ApiResponse<TripEndResponse> endTrip(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long tripId,
            @Valid @RequestBody TripEndRequest request) {
        return ApiResponse.ok(tripService.endTrip(userResolver.resolve(principalUserId, testUserId), tripId, request));
    }

    @GetMapping
    public ApiResponse<TripListResponse> getTrips(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "INVALID_PAGE") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "INVALID_SIZE")
            @Max(value = 50, message = "INVALID_SIZE") int size) {
        return ApiResponse.ok(tripService.getTrips(userResolver.resolve(principalUserId, testUserId), page, size));
    }

    @GetMapping("/{tripId}")
    public ApiResponse<TripDetailResponse> getTrip(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long tripId) {
        return ApiResponse.ok(tripService.getTrip(userResolver.resolve(principalUserId, testUserId), tripId));
    }
}
