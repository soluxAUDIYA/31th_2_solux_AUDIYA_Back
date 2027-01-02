package com.solux31th.audiya.domain.trip.dto.response;

import com.solux31th.audiya.domain.trip.entity.TripReport;

import java.time.LocalDateTime;

// 귀가 리포트. totalDuration: 초, totalDistance: 미터
public record TripReportResponse(
        Long tripReportId,
        Long tripId,
        Integer totalDuration,
        Integer totalDistance,
        int passedCctvCount,
        int passedLightCount,
        LocalDateTime arrivedAt,
        boolean arrivalNotified
) {
    public static TripReportResponse from(TripReport report) {
        return new TripReportResponse(report.getId(), report.getTripId(), report.getTotalDuration(),
                report.getTotalDistance(), report.getPassedCctvCount(), report.getPassedLightCount(),
                report.getArrivedAt(), report.isArrivalNotified());
    }
}
