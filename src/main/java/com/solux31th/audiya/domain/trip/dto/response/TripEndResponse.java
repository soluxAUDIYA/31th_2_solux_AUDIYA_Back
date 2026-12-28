package com.solux31th.audiya.domain.trip.dto.response;

import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;

import java.time.LocalDateTime;

// 귀가 종료 결과. 도착(COMPLETED)이면 tripReportId가 있고, 취소면 null
public record TripEndResponse(
        Long tripId,
        TripStatus status,
        LocalDateTime endedAt,
        Long tripReportId
) {
    public static TripEndResponse of(Trip trip, Long tripReportId) {
        return new TripEndResponse(trip.getId(), trip.getStatus(), trip.getEndedAt(), tripReportId);
    }
}
