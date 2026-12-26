package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.dto.RiskEventResponse;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.service.RiskEventService;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
public class RiskEventController {
    private final RiskEventService service;
    private final String serviceToken;

    public RiskEventController(RiskEventService service,
                               @Value("${app.emergency.trip-service-token:}") String serviceToken) {
        this.service = service;
        this.serviceToken = serviceToken;
    }

    @PostMapping("/emergencies/trips/{tripId}/risk-events")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResponseEntity<ApiResponse<RiskEventResponse>> receive(
            @AuthenticationPrincipal Long userId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long tripId, @Valid @RequestBody RiskEventRequest request) {
        if (userId != null) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (serviceToken.isBlank() || authorization == null || !MessageDigest.isEqual(
                ("Bearer " + serviceToken).getBytes(StandardCharsets.UTF_8),
                authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        try {
            RiskEventResponse response;
            try {
                response = service.receive(tripId, request);
            } catch (DataIntegrityViolationException ex) {
                // 서로 다른 귀가에서 동일 ID가 동시에 저장되면 롤백 후 먼저 저장된 요청과 비교한다.
                response = service.replay(tripId, request).orElseThrow(() -> ex);
            }
            return ResponseEntity.accepted().body(ApiResponse.of(SuccessCode.ACCEPTED, response));
        } catch (DataAccessException | TransactionException ex) {
            throw new BusinessException(EmergencyErrorCode.RISK_EVENT_UNAVAILABLE);
        }
    }
}
