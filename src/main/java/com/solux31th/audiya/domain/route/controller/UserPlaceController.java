package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.request.UserPlaceCreateRequest;
import com.solux31th.audiya.domain.route.dto.request.UserPlaceUpdateRequest;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceCreateResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceListResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceResponse;
import com.solux31th.audiya.domain.route.service.UserPlaceService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user-places")
@RequiredArgsConstructor
public class UserPlaceController {

    private final UserPlaceService userPlaceService;

    @GetMapping
    public ApiResponse<UserPlaceListResponse> getPlaces(
            @AuthenticationPrincipal Long userId) {
        return ApiResponse.ok(userPlaceService.getPlaces(userId));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<UserPlaceCreateResponse>> createPlace(
            @AuthenticationPrincipal Long userId,
            @Valid @RequestBody UserPlaceCreateRequest request) {
        UserPlaceCreateResponse data =
                userPlaceService.createPlace(userId, request);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @PatchMapping("/{userPlaceId}")
    public ApiResponse<UserPlaceResponse> updatePlace(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long userPlaceId,
            @Valid @RequestBody UserPlaceUpdateRequest request) {
        return ApiResponse.ok(
                userPlaceService.updatePlace(userId, userPlaceId, request));
    }

    @DeleteMapping("/{userPlaceId}")
    public ApiResponse<Void> deletePlace(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long userPlaceId) {
        userPlaceService.deletePlace(userId, userPlaceId);
        return ApiResponse.ok();
    }
}
