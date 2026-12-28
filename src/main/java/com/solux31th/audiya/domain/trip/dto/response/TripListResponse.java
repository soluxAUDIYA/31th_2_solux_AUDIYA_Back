package com.solux31th.audiya.domain.trip.dto.response;

import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// 귀가 기록 목록 (최신순, page/size 페이징)
public record TripListResponse(
        List<TripSummary> trips,
        int page,
        int size,
        long totalElements,
        boolean hasNext
) {
    public static TripListResponse of(Page<Trip> trips, Map<Long, TripReport> reportsByTripId) {
        List<TripSummary> items = trips.getContent().stream()
                .map(trip -> TripSummary.of(trip, reportsByTripId.get(trip.getId())))
                .toList();
        return new TripListResponse(items, trips.getNumber(), trips.getSize(), trips.getTotalElements(),
                trips.hasNext());
    }

    // totalDistance(미터), totalDuration(초)은 리포트가 있을 때만 값이 있다
    public record TripSummary(
            Long tripId,
            String originName,
            String destinationName,
            TripStatus status,
            LocalDateTime createdAt,
            LocalDateTime startedAt,
            LocalDateTime endedAt,
            Integer totalDistance,
            Integer totalDuration
    ) {
        static TripSummary of(Trip trip, TripReport report) {
            return new TripSummary(
                    trip.getId(), trip.getOriginName(), trip.getDestinationName(), trip.getStatus(),
                    trip.getCreatedAt(), trip.getStartedAt(), trip.getEndedAt(),
                    report == null ? null : report.getTotalDistance(),
                    report == null ? null : report.getTotalDuration());
        }
    }
}
