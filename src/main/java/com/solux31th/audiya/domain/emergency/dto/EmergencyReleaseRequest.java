package com.solux31th.audiya.domain.emergency.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

public record EmergencyReleaseRequest(
        @NotNull @PositiveOrZero Long expectedVersion,
        @NotNull @Pattern(regexp = "BUTTON") String releaseMethod
) {}
