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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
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

    // 귀가 행을 잠근다. 같은 귀가의 위치가 연달아 와도 추적 상태(Redis)를 차례로 갱신해서
    // 이탈·정지가 두 번 판정되지 않고, 종료 요청과 겹쳐도 끝난 귀가에 판정하지 않는다.
    // 판정된 위험은 결과에 담아 돌려주고, 위험 이벤트 전달은 이 트랜잭션이 끝난 뒤 TripLocationService가 한다
    @Transactional
    public TrackingResult recordLocation(Long userId, Long tripId, TripLocationRequest request) {
        if (policy.isTooFarInFuture(request.recordedAt(), LocalDateTime.now(ZONE))) {
            throw new BusinessException(TripErrorCode.LOCATION_TIME_IN_FUTURE);
        }
        Trip trip = tripService.getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_IN_PROGRESS);
        }
        List<TripRiskEvent> risks = new ArrayList<>();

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
        Reliability reliability = checkReliability(state, current, request);
        if (reliability == Reliability.STALE) {
            return unchanged(state, risks);
        }
        if (reliability == Reliability.TOO_FAST) {
            // 한 번 튄 좌표는 거른다. 하지만 너무 빠른 위치가 연속되면(차량 탑승 등) 실제 이동으로 보고 받아들인다.
            // 그렇지 않으면 빠른 이동이 이어지는 동안 위치·이탈 판정이 계속 멈춘다
            int jumpCount = state.jumpCount() + 1;
            if (jumpCount < policy.jumpAcceptCount()) {
                TrackingState skipped = state.withJumpCount(jumpCount);
                trackingStore.save(tripId, skipped);
                return unchanged(skipped, risks);
            }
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
            risks.add(risk(trip, TripRiskType.OFF_ROUTE, request, String.format("경로에서 %dm 벗어남 (연속 %d회)",
                    Math.round(distanceToPath), offRouteCount)));
            offRouteNotified = true;
        }

        // 장시간 정지: 기준점 반경 안에 기준 시간 넘게 머물고, 그동안 평균 이동 속도가 느림 (목적지 근처 제외).
        // - 기준점은 반경을 벗어날 때만 바꾼다. 순간 속도로 바꾸면 GPS가 몇 m만 흔들려도 타이머가 초기화된다
        // - 평균 속도는 기준점 이후 실제로 움직인 거리 ÷ 경과 시간. 마지막으로 이동거리에 반영한 위치(moveRef)에서
        //   max(stop-jitter-m, accuracy × 2)보다 멀어졌을 때만 그 거리를 더하고 moveRef를 옮긴다.
        //   직전 위치와만 비교하면 5초에 5m씩 여러 번 움직인 이동이 매번 기준 이하라 전부 버려진다.
        //   반경 안에서 계속 왕복하는 사람은 정지가 아니고, 제자리에서 흔들리는 좌표는 정지다
        //   (다만 왕복 폭이 흔들림 기준보다 작으면 흔들림과 구분하지 못한다)
        // - 기준 시간이 지났는데 평균 속도가 빠르면(왕복 중) 측정 구간을 새로 시작한다. 그래야 오래 왕복한 뒤
        //   멈춘 경우에도 쌓인 이동거리 때문에 판정이 늦어지지 않는다 (지연은 최대 약 두 구간)
        Double anchorLat = state.anchorLat();
        Double anchorLng = state.anchorLng();
        LocalDateTime anchorAt = state.anchorAt();
        boolean stoppedNotified = state.stoppedNotified();
        double anchorPathDistance = state.anchorPathDistance();
        Double moveRefLat = state.moveRefLat();
        Double moveRefLng = state.moveRefLng();
        double fromAnchor = state.hasAnchor() ? GeoUtils.distance(new GeoPoint(anchorLat, anchorLng), current) : 0;
        if (!state.hasAnchor() || fromAnchor > policy.stopRadius()) {
            anchorLat = current.lat();
            anchorLng = current.lng();
            anchorAt = request.recordedAt();
            stoppedNotified = false;
            anchorPathDistance = 0;
            moveRefLat = current.lat();
            moveRefLng = current.lng();
        } else {
            // 이전 버전 상태(moveRef 없음)는 직전 위치에서 시작한다
            GeoPoint moveRef = state.hasMoveRef() ? new GeoPoint(moveRefLat, moveRefLng)
                    : state.hasLastLocation() ? new GeoPoint(state.lastLat(), state.lastLng()) : current;
            double moved = GeoUtils.distance(moveRef, current);
            if (moved > policy.stopMoveThreshold(request.accuracy())) {
                anchorPathDistance += moved;
                moveRef = current;
            }
            moveRefLat = moveRef.lat();
            moveRefLng = moveRef.lng();
        }
        double stayedSeconds = secondsBetween(anchorAt, request.recordedAt());
        if (!stoppedNotified && stayedSeconds >= policy.stopSeconds()) {
            boolean slow = anchorPathDistance / stayedSeconds < policy.stopSpeed();
            if (slow && GeoUtils.distance(current, destination) > policy.arrivalRadius()) {
                long stoppedSeconds = (long) stayedSeconds;
                risks.add(risk(trip, TripRiskType.STOPPED, request, String.format("반경 %dm 안에서 %d초 이상 정지",
                        Math.round(policy.stopRadius()), stoppedSeconds)));
                stoppedNotified = true;
            } else if (!slow) {
                anchorAt = request.recordedAt();
                anchorPathDistance = 0;
            }
        }

        TrackingState next = new TrackingState(current.lat(), current.lng(), request.recordedAt(),
                offRouteCount, offRouteNotified, anchorLat, anchorLng, anchorAt, stoppedNotified, remaining, eta, 0,
                anchorPathDistance, moveRefLat, moveRefLng);
        trackingStore.save(tripId, next);
        restoreNotifiedOnRollback(tripId, risks);
        return new TrackingResult(new TripLocationResponse(remaining, eta, isOffRoute(next)), risks);
    }

    // 알림 완료 플래그는 커밋 전에 Redis에 저장되고, Redis 쓰기는 DB 롤백과 함께 되돌아가지 않는다.
    // 커밋이 실패하면 예외가 TripLocationService의 전달보다 먼저 나가서 위험이 전달되지 않는데 플래그만 남으므로,
    // 그때는 플래그를 '아직 안 보냄'으로 되돌려 같은 상황이 이어지면 다음 위치에서 다시 판정하게 한다.
    // (Redis 저장 자체를 커밋 뒤로 미루면 귀가 행 잠금이 풀린 뒤에 저장하게 되어 동시 요청이 이전 상태를 읽는다)
    private void restoreNotifiedOnRollback(Long tripId, List<TripRiskEvent> risks) {
        if (risks.isEmpty() || !TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        boolean offRoute = risks.stream().anyMatch(risk -> risk.type() == TripRiskType.OFF_ROUTE);
        boolean stopped = risks.stream().anyMatch(risk -> risk.type() == TripRiskType.STOPPED);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    return;
                }
                try {
                    trackingStore.find(tripId).ifPresent(state ->
                            trackingStore.save(tripId, state.withUndelivered(offRoute, stopped)));
                } catch (RuntimeException e) {
                    log.error("롤백 후 알림 플래그 복구 실패 tripId={} offRoute={} stopped={}", tripId, offRoute, stopped, e);
                }
            }
        });
    }

    public TripProgressResponse getProgress(Long userId, Long tripId) {
        Trip trip = tripService.getOwnedTrip(userId, tripId);
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_IN_PROGRESS);
        }
        // 시작 시각은 TripService.startTrip에서 LocalDateTime.now()(JVM 기본 시간대)로 기록되므로 같은 기준으로 비교한다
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
    private enum Reliability { OK, STALE, TOO_FAST }

    // STALE: 마지막 위치보다 이전(또는 같은) 시각 → 항상 버림
    // TOO_FAST: 걸어서 불가능한 속도로 튐 → 연속될 때만 받아들임
    private Reliability checkReliability(TrackingState state, GeoPoint current, TripLocationRequest request) {
        if (!state.hasLastLocation()) {
            return Reliability.OK;
        }
        double seconds = secondsBetween(state.lastRecordedAt(), request.recordedAt());
        if (seconds <= 0) {
            return Reliability.STALE;
        }
        double speed = GeoUtils.distance(new GeoPoint(state.lastLat(), state.lastLng()), current) / seconds;
        return speed <= policy.maxSpeed() ? Reliability.OK : Reliability.TOO_FAST;
    }

    private TrackingResult unchanged(TrackingState state, List<TripRiskEvent> risks) {
        return new TrackingResult(
                new TripLocationResponse(state.remainingDistance(), state.etaSeconds(), isOffRoute(state)), risks);
    }

    // 직전 위치에서 이번 위치까지의 속도 (m/s). 직전 위치가 없으면 0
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

    // 위험 전달(RiskEventService)이 일시적으로 실패했을 때 호출한다. 해당 판정을 '아직 안 보냄'으로 되돌려서
    // 상황이 이어지면 다음 위치(약 5초 뒤)에서 다시 판정하고 다시 전달한다. eventId는 발생 시각이 달라 새로 만들어진다
    @Transactional
    public void markUndelivered(Long userId, Long tripId, TripRiskType type) {
        tripService.getOwnedTripForUpdate(userId, tripId);
        trackingStore.find(tripId).ifPresent(state -> trackingStore.save(tripId, state.withUndelivered(
                type == TripRiskType.OFF_ROUTE, type == TripRiskType.STOPPED)));
    }

    // 두 시각 사이 초. 약 5초 주기라 4.9초 같은 간격도 오므로 밀리초까지 살린다 (toSeconds()는 소수를 버림)
    private static double secondsBetween(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from, to).toMillis() / 1000.0;
    }

    private TripRiskEvent risk(Trip trip, TripRiskType type, TripLocationRequest request, String reason) {
        Instant occurredAt = request.recordedAt().atZone(ZONE).toInstant();
        // 초 미만 간격의 위치도 받으므로 밀리초까지 넣어 발생 시각이 다른 이벤트가 같은 ID가 되지 않게 한다
        String eventId = type.name() + ":" + trip.getId() + ":" + occurredAt.toEpochMilli();
        log.info("귀가 위험 판정 tripId={} type={} reason={} eventId={}", trip.getId(), type, reason, eventId);
        return new TripRiskEvent(trip.getId(), trip.getUserId(), type, reason,
                request.latitude(), request.longitude(), occurredAt, eventId);
    }

    // 위치 저장 결과와 이번 위치에서 판정된 위험 목록
    public record TrackingResult(TripLocationResponse response, List<TripRiskEvent> risks) {
    }

    private static BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }
}
