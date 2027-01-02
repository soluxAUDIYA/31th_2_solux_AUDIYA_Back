package com.solux31th.audiya.domain.emergency.dto;

import java.time.Instant;

public record ArrivalNotificationResponse(Long tripId, String notificationType, String notificationStatus,
                                          Instant requestedAt) {}
