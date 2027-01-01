package com.solux31th.audiya.domain.emergency.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record ArrivalNotificationRequest(@NotBlank @Size(max = 95) String eventId, @NotNull Instant arrivedAt) {}
