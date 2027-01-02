package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;

import java.util.List;
import java.util.Objects;

public record EmergencySnapshot(String id, EmergencyStateResponse state, boolean ended) {

    public List<String> eventsSince(EmergencySnapshot previous) {
        if (ended) {
            return List.of("TRIP_ENDED");
        }
        if (previous != null && state.emergencyEventId() != null
                && state.emergencyEventId().equals(previous.state.emergencyEventId())
                && state.state().equals(previous.state.state())) {
            if ("ESCALATED".equals(state.state())
                    && !Objects.equals(state.notificationStatus(), previous.state.notificationStatus())) {
                return List.of("NOTIFICATION_UPDATED");
            }
            if (Objects.equals(state.checkInStatus(), previous.state.checkInStatus())) {
                return state.triggerTypes().equals(previous.state.triggerTypes()) ? List.of() : List.of("SYNC");
            }
        }

        return switch (state.state()) {
            case "WATCH" -> List.of("NO_RESPONSE".equals(state.checkInStatus()) ? "COUNTDOWN_STARTED" : "CHECK_IN");
            case "ESCALATED" -> "UNKNOWN".equals(state.notificationStatus())
                    ? List.of("ESCALATED") : List.of("ESCALATED", "NOTIFICATION_UPDATED");
            default -> List.of(previous == null && id.endsWith(":0") ? "SYNC" : "RELEASED");
        };
    }
}
