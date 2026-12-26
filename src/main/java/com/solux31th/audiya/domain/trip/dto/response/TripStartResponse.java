package com.solux31th.audiya.domain.trip.dto.response;

import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;

import java.time.LocalDateTime;

// 귀가 시작 결과. routeId는 선택한 경로 (없으면 null)
public record TripStartResponse(
        Long tripId,
        TripStatus status,
        Long routeId,
        LocalDateTime startedAt
) {
    public static TripStartResponse of(Trip trip, Long routeId) {
        return new TripStartResponse(trip.getId(), trip.getStatus(), routeId, trip.getStartedAt());
    }
}
