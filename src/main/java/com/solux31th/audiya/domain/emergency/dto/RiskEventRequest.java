package com.solux31th.audiya.domain.emergency.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record RiskEventRequest(
        @NotBlank @Size(max = 95) String eventId,
        @NotNull @Pattern(regexp = "OFF_ROUTE|STOPPED") String type,
        @NotBlank String reason,
        @NotNull Instant occurredAt
) {}
