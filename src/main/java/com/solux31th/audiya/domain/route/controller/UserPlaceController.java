package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.request.UserPlaceCreateRequest;
import com.solux31th.audiya.domain.route.dto.request.UserPlaceUpdateRequest;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceCreateResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceListResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceResponse;
import com.solux31th.audiya.domain.route.service.UserPlaceService;
import com.solux31th.audiya.domain.trip.support.RequestUserResolver;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user-places")
@RequiredArgsConstructor
public class UserPlaceController {

    private final UserPlaceService userPlaceService;
    private final RequestUserResolver userResolver;

    @GetMapping
    public ApiResponse<UserPlaceListResponse> getPlaces(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId) {
        return ApiResponse.ok(userPlaceService.getPlaces(userResolver.resolve(principalUserId, testUserId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<UserPlaceCreateResponse>> createPlace(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @Valid @RequestBody UserPlaceCreateRequest request) {
        UserPlaceCreateResponse data =
                userPlaceService.createPlace(userResolver.resolve(principalUserId, testUserId), request);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @PatchMapping("/{userPlaceId}")
    public ApiResponse<UserPlaceResponse> updatePlace(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long userPlaceId,
            @Valid @RequestBody UserPlaceUpdateRequest request) {
        return ApiResponse.ok(
                userPlaceService.updatePlace(userResolver.resolve(principalUserId, testUserId), userPlaceId, request));
    }

    @DeleteMapping("/{userPlaceId}")
    public ApiResponse<Void> deletePlace(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long userPlaceId) {
        userPlaceService.deletePlace(userResolver.resolve(principalUserId, testUserId), userPlaceId);
        return ApiResponse.ok();
    }
}
