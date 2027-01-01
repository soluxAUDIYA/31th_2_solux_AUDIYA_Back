package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationRequest;
import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationResponse;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.service.ArrivalNotificationService;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class ArrivalNotificationController {
    private final ArrivalNotificationService service;

    @Value("${app.emergency.trip-service-token:}")
    private String serviceToken;

    @PostMapping("/emergencies/trips/{tripId}/arrival-notifications")
    public ResponseEntity<ApiResponse<ArrivalNotificationResponse>> receive(
            @AuthenticationPrincipal Long userId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @PathVariable Long tripId, @Valid @RequestBody ArrivalNotificationRequest request) {
        TripServiceAuth.verify(userId, authorization, serviceToken);
        try {
            var response = service.receive(tripId, request)
                    .orElseThrow(() -> new BusinessException(EmergencyErrorCode.ARRIVAL_UNAVAILABLE));
            return ResponseEntity.accepted().body(ApiResponse.of(SuccessCode.ACCEPTED, response));
        } catch (DataAccessException | TransactionException ex) {
            if (ex instanceof DataIntegrityViolationException && service.eventUsedByOtherTrip(tripId, request.eventId())) {
                throw new BusinessException(EmergencyErrorCode.ARRIVAL_CONFLICT);
            }
            throw new BusinessException(EmergencyErrorCode.ARRIVAL_UNAVAILABLE);
        }
    }
}
