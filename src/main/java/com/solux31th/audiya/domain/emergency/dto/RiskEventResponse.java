package com.solux31th.audiya.domain.emergency.dto;

public record RiskEventResponse(
        String eventId, boolean accepted, boolean duplicate, Long emergencyEventId, String state
) {}
