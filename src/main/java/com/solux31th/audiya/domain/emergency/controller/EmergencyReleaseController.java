package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.emergency.dto.EmergencyReleaseRequest;
import com.solux31th.audiya.domain.emergency.dto.EmergencyReleaseResponse;
import com.solux31th.audiya.domain.emergency.service.EmergencyReleaseService;
import com.solux31th.audiya.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EmergencyReleaseController {

    private final EmergencyReleaseService service;

    @PostMapping("/trips/{tripId}/emergency/{emergencyEventId}/release")
    public ApiResponse<EmergencyReleaseResponse> release(
            @AuthenticationPrincipal Long userId, @PathVariable Long tripId, @PathVariable Long emergencyEventId,
            @Parameter(required = true)
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody EmergencyReleaseRequest request) {
        return ApiResponse.ok(service.release(userId, tripId, emergencyEventId, key, request));
    }
}
