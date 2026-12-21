package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;

import java.util.List;

public record EmergencySnapshot(String id, EmergencyStateResponse state, boolean ended) {

    public List<String> eventsSince(EmergencySnapshot previous) {
        if (ended) {
            return List.of("TRIP_ENDED");
        }
        return switch (state.state()) {
            case "WATCH" -> List.of(state.countdownEndsAt() == null ? "CHECK_IN" : "COUNTDOWN_STARTED");
            case "ESCALATED" -> {
                if (previous != null && state.emergencyEventId().equals(previous.state.emergencyEventId())
                        && "ESCALATED".equals(previous.state.state())) {
                    yield List.of("NOTIFICATION_UPDATED");
                }
                yield "UNKNOWN".equals(state.notificationStatus())
                        ? List.of("ESCALATED") : List.of("ESCALATED", "NOTIFICATION_UPDATED");
            }
            default -> List.of(previous == null && id.endsWith(":0") ? "SYNC" : "RELEASED");
        };
    }
}
