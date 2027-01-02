package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.service.SafetyFacilityService;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripLocation;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.repository.TripLocationRepository;
import com.solux31th.audiya.domain.trip.tracking.TrackingPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// 도착한 귀가의 리포트 계산
// - 소요 시간: 시작 ~ 종료
// - 이동 거리: 정확도가 괜찮은 위치 기록을 이은 거리 (기록이 2개 미만이면 선택 경로 거리)
// - 통과 시설 수: 이동 궤적(없으면 선택 경로) 선까지 거리가 반경(가로등 20m, CCTV 50m) 이하인 시설 수
//   (경로 점수와 같은 기준)
@Component
public class TripReportCalculator {

    private final TripLocationRepository tripLocationRepository;
    private final RouteRepository routeRepository;
    private final SafetyFacilityService safetyFacilityService;
    private final TrackingPolicy policy;
    private final double lightRadius;
    private final double cctvRadius;

    public TripReportCalculator(TripLocationRepository tripLocationRepository, RouteRepository routeRepository,
                                SafetyFacilityService safetyFacilityService, TrackingPolicy policy,
                                @Value("${app.route.score.light-radius-m:20}") double lightRadius,
                                @Value("${app.route.score.cctv-radius-m:50}") double cctvRadius) {
        this.tripLocationRepository = tripLocationRepository;
        this.routeRepository = routeRepository;
        this.safetyFacilityService = safetyFacilityService;
        this.policy = policy;
        this.lightRadius = lightRadius;
        this.cctvRadius = cctvRadius;
    }

    // trip은 이미 COMPLETED로 바뀌어 endedAt이 있어야 한다
    public TripReport calculate(Trip trip) {
        List<GeoPoint> trail = reliableTrail(tripLocationRepository.findByTripIdOrderByRecordedAtAscIdAsc(trip.getId()));
        Route route = routeRepository.findByTripIdAndSelectedTrue(trip.getId()).orElse(null);
        List<GeoPoint> routePath = route == null ? List.of() : PathCodec.decode(route.getPath());

        Integer totalDistance;
        List<GeoPoint> passedPath;
        if (trail.size() >= 2) {
            totalDistance = (int) Math.round(GeoUtils.length(trail));
            passedPath = trail;
        } else {
            totalDistance = route == null ? null : route.getTotalDistance();
            passedPath = routePath;
        }

        int passedCctv = 0;
        int passedLight = 0;
        if (passedPath.size() >= 2) {
            List<SafetyFacility> facilities = safetyFacilityService.findInBox(
                    GeoUtils.boundingBox(passedPath, Math.max(lightRadius, cctvRadius)), null);
            passedLight = countPassed(passedPath, facilities, FacilityType.STREETLIGHT, lightRadius);
            passedCctv = countPassed(passedPath, facilities, FacilityType.CCTV, cctvRadius);
        }

        Integer totalDuration = trip.getStartedAt() == null || trip.getEndedAt() == null
                ? null
                : (int) Duration.between(trip.getStartedAt(), trip.getEndedAt()).toSeconds();

        return TripReport.builder()
                .tripId(trip.getId())
                .totalDuration(totalDuration)
                .totalDistance(totalDistance)
                .passedCctvCount(passedCctv)
                .passedLightCount(passedLight)
                .arrivedAt(trip.getEndedAt())
                .build();
    }

    // 정확도가 나쁜 위치와 걸어서 낼 수 없는 속도로 튄 위치를 뺀 궤적
    private List<GeoPoint> reliableTrail(List<TripLocation> locations) {
        List<GeoPoint> trail = new ArrayList<>();
        TripLocation last = null;
        for (TripLocation location : locations) {
            if (!policy.isPreciseEnough(location.getAccuracy())) {
                continue;
            }
            GeoPoint point = GeoPoint.of(location.getLatitude(), location.getLongitude());
            if (last != null) {
                long seconds = Duration.between(last.getRecordedAt(), location.getRecordedAt()).toSeconds();
                GeoPoint lastPoint = trail.get(trail.size() - 1);
                if (seconds <= 0 || GeoUtils.distance(lastPoint, point) / seconds > policy.maxSpeed()) {
                    continue;
                }
            }
            trail.add(point);
            last = location;
        }
        return trail;
    }

    private int countPassed(List<GeoPoint> path, List<SafetyFacility> facilities, FacilityType type, double radius) {
        return (int) facilities.stream()
                .filter(f -> f.getFacilityType() == type)
                .filter(f -> GeoUtils.project(path, GeoPoint.of(f.getLatitude(), f.getLongitude())).distanceToPath()
                        <= radius)
                .count();
    }
}
