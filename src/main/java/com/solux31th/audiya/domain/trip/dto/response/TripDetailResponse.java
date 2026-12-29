package com.solux31th.audiya.domain.trip.dto.response;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.entity.TripStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

// 귀가 기록 상세. route는 선택한 경로(path: [[경도, 위도], ...]), report는 도착한 귀가에만 있다 (없으면 null)
public record TripDetailResponse(
        Long tripId,
        String originName,
        BigDecimal originLat,
        BigDecimal originLng,
        String destinationName,
        BigDecimal destinationLat,
        BigDecimal destinationLng,
        TripStatus status,
        LocalDateTime createdAt,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        RouteSummary route,
        ReportSummary report
) {
    public static TripDetailResponse of(Trip trip, Route route, TripReport report) {
        return new TripDetailResponse(
                trip.getId(), trip.getOriginName(), trip.getOriginLat(), trip.getOriginLng(),
                trip.getDestinationName(), trip.getDestinationLat(), trip.getDestinationLng(),
                trip.getStatus(), trip.getCreatedAt(), trip.getStartedAt(), trip.getEndedAt(),
                route == null ? null : RouteSummary.from(route),
                report == null ? null : ReportSummary.from(report));
    }

    public record RouteSummary(
            Long routeId,
            RouteType routeType,
            Integer totalDistance,
            Integer totalTime,
            BigDecimal safetyScore,
            Integer cctvCount,
            BigDecimal brightRatio,
            boolean hasAccidentZone,
            List<List<Double>> path
    ) {
        static RouteSummary from(Route route) {
            return new RouteSummary(route.getId(), route.getRouteType(), route.getTotalDistance(),
                    route.getTotalTime(), route.getSafetyScore(), route.getCctvCount(), route.getBrightRatio(),
                    route.isHasAccidentZone(), PathCodec.toCoordinates(PathCodec.decode(route.getPath())));
        }
    }

    public record ReportSummary(
            Long tripReportId,
            Integer totalDuration,
            Integer totalDistance,
            int passedCctvCount,
            int passedLightCount,
            LocalDateTime arrivedAt
    ) {
        static ReportSummary from(TripReport report) {
            return new ReportSummary(report.getId(), report.getTotalDuration(), report.getTotalDistance(),
                    report.getPassedCctvCount(), report.getPassedLightCount(), report.getArrivedAt());
        }
    }
}
