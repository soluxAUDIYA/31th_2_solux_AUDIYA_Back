package com.solux31th.audiya.domain.emergency.dto;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;

import java.time.Instant;

public record EmergencyReleaseResponse(
        Long tripId, Long emergencyEventId, String state, String incidentStatus,
        Long version, String checkInStatus, Instant releasedAt, String notificationStatus
) {
    public static EmergencyReleaseResponse from(EmergencyEvent event, String notificationStatus) {
        return new EmergencyReleaseResponse(event.getTripId(), event.getId(), "NORMAL", event.getStatus().name(),
                event.getVersion(), "CONFIRMED", event.getResolvedAt(), notificationStatus);
    }
}
