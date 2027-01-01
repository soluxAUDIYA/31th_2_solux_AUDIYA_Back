package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.dto.request.TripLocationRequest;
import com.solux31th.audiya.domain.trip.dto.response.TripLocationResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripProgressResponse;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripLocation;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.domain.trip.event.TripRiskType;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.repository.TripLocationRepository;
import com.solux31th.audiya.domain.trip.tracking.TrackingPolicy;
import com.solux31th.audiya.domain.trip.tracking.TrackingState;
import com.solux31th.audiya.domain.trip.tracking.TripTrackingStore;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

// 귀가 중 위치 수신, 남은 거리·ETA 계산, 경로 이탈·장시간 정지 감지 (구현 세부 기준 1번)
// - 앱이 약 5초마다 위치를 보내고, 판정은 서버에서 한다
// - 경로 이탈: 경로선까지 최단거리가 50m(accuracy가 25m보다 나쁘면 accuracy × 2)를 넘는 상태가 연속 2회.
//   중간에 한 번이라도 기준 안으로 돌아오면 횟수를 0으로 리셋한다 (GPS 튐 무시)
// - 장시간 정지: 반경 20m 안에서 속도 0.5m/s 미만 상태가 180초 지속 (목적지 근처 제외)
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripTrackingService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final TripService tripService;
    private final RouteRepository routeRepository;
    private final TripLocationRepository tripLocationRepository;
    private final TripTrackingStore trackingStore;
    private final TrackingPolicy policy;
    private final ApplicationEventPublisher eventPublisher;

    // 귀가 행을 잠근다. 같은 귀가의 위치가 연달아 와도 추적 상태(Redis)를 차례로 갱신해서
    // 이탈·정지 이벤트가 두 번 나가지 않고, 종료 요청과 겹쳐도 끝난 귀가에 판정하지 않는다
    @Transactional
    public TripLocationResponse recordLocation(Long userId, Long tripId, TripLocationRequest request) {
        Trip trip = tripService.getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_IN_PROGRESS);
        }

        // 원본 위치는 모두 기록한다 (리포트 계산 시 다시 거른다)
        tripLocationRepository.save(TripLocation.builder()
                .tripId(tripId)
                .latitude(request.latitude())
                .longitude(request.longitude())
                .accuracy(request.accuracy())
                .recordedAt(request.recordedAt())
                .build());

        TrackingState state = trackingStore.find(tripId).orElse(TrackingState.empty());
        GeoPoint current = GeoPoint.of(request.latitude(), request.longitude());
        if (!isReliable(state, current, request)) {
            return new TripLocationResponse(state.remainingDistance(), state.etaSeconds(), isOffRoute(state));
        }

        Route route = routeRepository.findByTripIdAndSelectedTrue(tripId).orElse(null);
        List<GeoPoint> path = route == null ? List.of() : PathCodec.decode(route.getPath());
        GeoPoint destination = GeoPoint.of(trip.getDestinationLat(), trip.getDestinationLng());

        // 남은 거리·ETA
        int remaining;
        double distanceToPath;
        if (path.size() >= 2) {
            GeoUtils.Projection projection = GeoUtils.project(path, current);
            remaining = (int) Math.round(Math.max(0, GeoUtils.length(path) - projection.distanceAlong()));
            distanceToPath = projection.distanceToPath();
        } else {
            remaining = (int) Math.round(GeoUtils.distance(current, destination));
            distanceToPath = 0;
        }
        int eta = (int) Math.round(remaining / walkingSpeed(route));

        // 경로 이탈: 경로에서 기준 거리보다 먼 상태가 연속 N회
        int offRouteCount = distanceToPath > policy.offRouteDistance(request.accuracy())
                ? state.offRouteCount() + 1
                : 0;
        boolean offRouteNotified = offRouteCount > 0 && state.offRouteNotified();
        if (offRouteCount >= policy.offRouteCount() && !offRouteNotified) {
            publish(trip, TripRiskType.OFF_ROUTE, request, String.format("경로에서 %dm 벗어남 (연속 %d회)",
                    Math.round(distanceToPath), offRouteCount));
            offRouteNotified = true;
        }

        // 장시간 정지: 기준점 반경 안에서 느린 속도가 기준 시간 이상 (목적지 근처 제외)
        Double anchorLat = state.anchorLat();
        Double anchorLng = state.anchorLng();
        LocalDateTime anchorAt = state.anchorAt();
        boolean stoppedNotified = state.stoppedNotified();
        boolean moving = speedSinceLast(state, current, request) >= policy.stopSpeed();
        if (!state.hasAnchor() || moving
                || GeoUtils.distance(new GeoPoint(anchorLat, anchorLng), current) > policy.stopRadius()) {
            anchorLat = current.lat();
            anchorLng = current.lng();
            anchorAt = request.recordedAt();
            stoppedNotified = false;
        } else if (!stoppedNotified
                && Duration.between(anchorAt, request.recordedAt()).toSeconds() >= policy.stopSeconds()
                && GeoUtils.distance(current, destination) > policy.arrivalRadius()) {
            long stoppedSeconds = Duration.between(anchorAt, request.recordedAt()).toSeconds();
            publish(trip, TripRiskType.STOPPED, request, String.format("반경 %dm 안에서 %d초 이상 정지",
                    Math.round(policy.stopRadius()), stoppedSeconds));
            stoppedNotified = true;
        }

        TrackingState next = new TrackingState(current.lat(), current.lng(), request.recordedAt(),
                offRouteCount, offRouteNotified, anchorLat, anchorLng, anchorAt, stoppedNotified, remaining, eta);
        trackingStore.save(tripId, next);
        return new TripLocationResponse(remaining, eta, isOffRoute(next));
    }

    public TripProgressResponse getProgress(Long userId, Long tripId) {
        Trip trip = tripService.getOwnedTrip(userId, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_IN_PROGRESS);
        }
        long elapsed = trip.getStartedAt() == null ? 0
                : Math.max(0, Duration.between(trip.getStartedAt(), LocalDateTime.now()).toSeconds());

        TrackingState state = trackingStore.find(tripId).orElse(TrackingState.empty());
        if (state.hasLastLocation()) {
            return new TripProgressResponse(tripId, toDecimal(state.lastLat()), toDecimal(state.lastLng()),
                    state.lastRecordedAt(), state.remainingDistance(), state.etaSeconds(), elapsed, isOffRoute(state));
        }

        // 아직 판정에 쓴 위치가 없으면 경로 전체 거리·시간
        Route route = routeRepository.findByTripIdAndSelectedTrue(tripId).orElse(null);
        Integer remaining = route == null ? null : route.getTotalDistance();
        Integer eta = route == null ? null : route.getTotalTime();
        return new TripProgressResponse(tripId, null, null, null, remaining, eta, elapsed, false);
    }

    // 이전보다 오래된 위치거나, 걸어서 낼 수 없는 속도로 튄 위치는 판정에 쓰지 않는다.
    // 정확도가 나쁜 위치는 버리지 않고 이탈 기준 거리를 늘려서(accuracy × 2) 판정한다
    private boolean isReliable(TrackingState state, GeoPoint current, TripLocationRequest request) {
        if (!state.hasLastLocation()) {
            return true;
        }
        long seconds = Duration.between(state.lastRecordedAt(), request.recordedAt()).toSeconds();
        if (seconds <= 0) {
            return false;
        }
        double speed = GeoUtils.distance(new GeoPoint(state.lastLat(), state.lastLng()), current) / seconds;
        return speed <= policy.maxSpeed();
    }

    // 직전 위치에서 이번 위치까지의 속도 (m/s). 직전 위치가 없으면 0
    private double speedSinceLast(TrackingState state, GeoPoint current, TripLocationRequest request) {
        if (!state.hasLastLocation()) {
            return 0;
        }
        long seconds = Duration.between(state.lastRecordedAt(), request.recordedAt()).toSeconds();
        if (seconds <= 0) {
            return 0;
        }
        return GeoUtils.distance(new GeoPoint(state.lastLat(), state.lastLng()), current) / seconds;
    }

    private boolean isOffRoute(TrackingState state) {
        return state.offRouteCount() >= policy.offRouteCount();
    }

    // 경로의 예상 시간이 있으면 그 속도로, 없으면 기본 보행 속도로 ETA를 계산한다
    private double walkingSpeed(Route route) {
        if (route != null && route.getTotalDistance() != null && route.getTotalTime() != null
                && route.getTotalDistance() > 0 && route.getTotalTime() > 0) {
            return (double) route.getTotalDistance() / route.getTotalTime();
        }
        return policy.walkingSpeed();
    }

    private void publish(Trip trip, TripRiskType type, TripLocationRequest request, String reason) {
        Instant occurredAt = request.recordedAt().atZone(ZONE).toInstant();
        String eventId = type.name() + ":" + trip.getId() + ":" + occurredAt.getEpochSecond();
        log.info("귀가 위험 판정 tripId={} type={} reason={} eventId={}", trip.getId(), type, reason, eventId);
        eventPublisher.publishEvent(new TripRiskEvent(trip.getId(), trip.getUserId(), type, reason,
                request.latitude(), request.longitude(), occurredAt, eventId));
    }

    private static BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }
}
