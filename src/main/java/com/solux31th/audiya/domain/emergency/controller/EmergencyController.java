package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EmergencyController {

    private final EmergencyService emergencyService;

    @GetMapping("/trips/{tripId}/emergency")
    public ApiResponse<EmergencyStateResponse> getState(
            @AuthenticationPrincipal Long userId, @PathVariable Long tripId) {
        return ApiResponse.ok(emergencyService.getState(userId, tripId));
    }
}
