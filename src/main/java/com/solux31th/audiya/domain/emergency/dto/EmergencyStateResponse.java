package com.solux31th.audiya.domain.emergency.dto;

import java.time.Instant;
import java.util.List;

public record EmergencyStateResponse(
        Long tripId, Long emergencyEventId, String state, Long version,
        String checkInStatus, Instant checkInRequestedAt, Instant countdownEndsAt,
        Instant serverTime, List<String> triggerTypes, String notificationStatus
) {
    public static EmergencyStateResponse normal(Long tripId) {
        return new EmergencyStateResponse(tripId, null, "NORMAL", null,
                null, null, null, Instant.now(), List.of(), "NOT_REQUESTED");
    }
}
