package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.service.ManualSosService;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import io.swagger.v3.oas.annotations.Parameter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
public class ManualSosController {

    private final ManualSosService service;

    @PostMapping("/trips/{tripId}/emergency/sos")
    public ResponseEntity<ApiResponse<EmergencyStateResponse>> request(
            @AuthenticationPrincipal Long userId, @PathVariable Long tripId,
            @Parameter(required = true)
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody(required = false) JsonNode body) {
        if (body != null && (!body.isObject() || !body.isEmpty())) {
            throw new BusinessException(CommonErrorCode.MALFORMED_REQUEST);
        }
        return ResponseEntity.accepted().body(ApiResponse.of(SuccessCode.ACCEPTED, service.request(userId, tripId, key)));
    }
}
