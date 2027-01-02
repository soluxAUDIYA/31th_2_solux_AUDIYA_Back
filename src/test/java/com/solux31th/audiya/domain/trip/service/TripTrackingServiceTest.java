package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.dto.request.TripLocationRequest;
import com.solux31th.audiya.domain.trip.dto.response.TripLocationResponse;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.domain.trip.event.TripRiskType;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.repository.TripLocationRepository;
import com.solux31th.audiya.domain.trip.tracking.TrackingPolicy;
import com.solux31th.audiya.domain.trip.tracking.TrackingState;
import com.solux31th.audiya.domain.trip.tracking.TripTrackingStore;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TripTrackingServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long TRIP_ID = 10L;
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 16, 22, 0, 0);

    // 남북 약 400m 직선 경로 (37.5465 → 37.5501, 경도 126.9648)
    // 0.000045도 ≈ 5m. 5초마다 5m씩 0 → 5 → 10 → 15 → 10 → 5m를 오가는 1m/s 왕복
    private static final double[] PACING_OFFSETS = {0, 0.000045, 0.00009, 0.000135, 0.00009, 0.000045};

    private static final List<GeoPoint> PATH = List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.5501, 126.9648));

    @Mock
    private TripService tripService;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private TripLocationRepository tripLocationRepository;

    private final InMemoryStore store = new InMemoryStore();
    private TripTrackingService service;
    private final List<TripRiskEvent> risks = new ArrayList<>();

    @BeforeEach
    void setUp() {
        TrackingPolicy policy = new TrackingPolicy(50, 2, 25, 10, 20, 0.5, 180, 50, 1.1, 300, 3, 4);
        service = new TripTrackingService(tripService, routeRepository, tripLocationRepository, store, policy);
        Trip trip = trip();
        trip.start(T0);
        given(tripService.getOwnedTripForUpdate(USER_ID, TRIP_ID)).willReturn(trip);
        Route route = Route.builder().tripId(TRIP_ID).routeType(RouteType.SAFE).totalDistance(400).totalTime(360)
                .path(PathCodec.encode(PATH)).build();
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.of(route));
    }

    @Test
    @DisplayName("경로 위 위치면 남은 거리와 ETA를 계산한다")
    void onRoute() {
        TripLocationResponse response = send(location(37.5483, 126.9648, 5f, T0));

        assertThat(response.offRoute()).isFalse();
        assertThat(response.remainingDistance()).isBetween(195, 205);
        assertThat(response.etaSeconds()).isBetween(175, 185);
    }

    @Test
    @DisplayName("경로에서 50m 넘게 떨어진 위치가 연속 2번이면 OFF_ROUTE 이벤트를 한 번만 발행한다")
    void offRoute() {
        // 경도 0.0008 ≈ 70m 동쪽
        for (int i = 0; i < 4; i++) {
            send(location(37.5470 + i * 0.0002, 126.9656, 5f, T0.plusSeconds(15L * i)));
        }
        assertThat(risks).hasSize(1);
        assertThat(risks.get(0).type()).isEqualTo(TripRiskType.OFF_ROUTE);
        assertThat(risks.get(0).eventId()).startsWith("OFF_ROUTE:" + TRIP_ID + ":");
        assertThat(risks.get(0).eventId().length()).isLessThanOrEqualTo(95);
        assertThat(risks.get(0).reason()).contains("경로에서").contains("연속 2회");
        assertThat(risks.get(0).occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("반경 20m 안에서 0.5m/s 미만으로 180초 넘게 머물면 STOPPED 이벤트를 발행한다")
    void stopped() {
        send(location(37.5475, 126.9648, 5f, T0));
        send(location(37.5475, 126.9648, 5f, T0.plusSeconds(60)));
        send(location(37.5475, 126.9648, 5f, T0.plusSeconds(120)));
        assertThat(risks).isEmpty();
        send(location(37.5475, 126.9648, 5f, T0.plusSeconds(185)));
        assertThat(risks).hasSize(1);
        assertThat(risks.get(0).type()).isEqualTo(TripRiskType.STOPPED);
        assertThat(risks.get(0).reason()).contains("정지");
    }

    @Test
    @DisplayName("accuracy가 나쁘면 이탈 기준이 accuracy × 2로 늘어나 70m 벗어나도 이탈이 아니다")
    void inaccurateLocationUsesWiderThreshold() {
        for (int i = 0; i < 4; i++) {
            send(location(37.5470, 126.9656, 120f, T0.plusSeconds(15L * i)));
        }

        verify(tripLocationRepository, times(4)).save(any());
        assertThat(risks).isEmpty();
    }

    @Test
    @DisplayName("accuracy 30m면 기준이 60m라서 70m 벗어난 위치는 이탈로 센다")
    void accuracy30UsesSixtyMeters() {
        send(location(37.5470, 126.9656, 30f, T0));
        send(location(37.5472, 126.9656, 30f, T0.plusSeconds(5)));

        assertThat(risks).hasSize(1);
    }

    @Test
    @DisplayName("한 번이라도 기준 안으로 돌아오면 이탈 횟수가 0으로 리셋된다")
    void resetWhenBackOnRoute() {
        send(location(37.5470, 126.9656, 5f, T0));
        send(location(37.5472, 126.9648, 5f, T0.plusSeconds(15)));
        send(location(37.5474, 126.9656, 5f, T0.plusSeconds(30)));

        assertThat(risks).isEmpty();
    }

    @Test
    @DisplayName("진행 중이 아닌 귀가에는 위치를 보낼 수 없다")
    void notInProgress() {
        given(tripService.getOwnedTripForUpdate(USER_ID, TRIP_ID)).willReturn(trip());

        assertThatThrownBy(() -> send(location(37.5470, 126.9648, 5f, T0)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_IN_PROGRESS);
    }

    @Test
    @DisplayName("서버 시각보다 허용 오차(5분) 넘게 늦은 시각은 저장하지 않고 LOCATION_TIME_IN_FUTURE")
    void futureRecordedAtRejected() {
        LocalDateTime future = LocalDateTime.now(java.time.ZoneId.of("Asia/Seoul")).plusHours(1);

        assertThatThrownBy(() -> send(location(37.5475, 126.9648, 5f, future)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.LOCATION_TIME_IN_FUTURE);
        verify(tripLocationRepository, never()).save(any());
    }

    @Test
    @DisplayName("4.9초 간격도 밀리초까지 계산해서, 약 2.2m씩 오가는 0.45m/s 움직임은 정지로 판정한다")
    void subSecondIntervalKeepsStopped() {
        // 0.00002도 ≈ 2.2m. 4.9초마다 오가면 실제 속도 ≈ 0.45m/s (초를 버리면 4초로 계산돼 0.55m/s가 된다)
        for (int i = 0; i <= 38; i++) {
            double lat = i % 2 == 0 ? 37.5475 : 37.54752;
            send(location(lat, 126.9648, 5f, T0.plusNanos(4_900_000_000L * i)));
        }

        assertThat(risks).extracting(TripRiskEvent::type).containsExactly(TripRiskType.STOPPED);
    }

    @Test
    @DisplayName("한 번만 튄 좌표(5초에 1km)는 거르고, 다음 정상 위치부터 다시 판정한다")
    void singleJumpIgnored() {
        send(location(37.5470, 126.9648, 5f, T0));
        TripLocationResponse jumped = send(location(37.5560, 126.9648, 5f, T0.plusSeconds(5)));
        send(location(37.5472, 126.9648, 5f, T0.plusSeconds(10)));
        send(location(37.5474, 126.9648, 5f, T0.plusSeconds(15)));

        assertThat(jumped.offRoute()).isFalse();
        assertThat(risks).isEmpty();
        assertThat(store.find(TRIP_ID).orElseThrow().jumpCount()).isZero();
        assertThat(store.find(TRIP_ID).orElseThrow().lastLat()).isEqualTo(37.5474);
    }

    @Test
    @DisplayName("15m/s 이동이 이어지면(차량 탑승 등) 3번째마다 받아들여 위치를 갱신하고 경로 이탈을 판정한다")
    void sustainedFastMovementAccepted() {
        // 경로(경도 126.9648 세로선)에서 동쪽으로 5초마다 약 75m(15m/s)씩 멀어진다. 경도 0.00085도 ≈ 75m
        send(location(37.5470, 126.9648, 5f, T0));
        for (int i = 1; i <= 6; i++) {
            send(location(37.5470, 126.9648 + 0.00085 * i, 5f, T0.plusSeconds(5L * i)));
        }

        assertThat(store.find(TRIP_ID).orElseThrow().lastLng()).isEqualTo(126.9648 + 0.00085 * 6);
        assertThat(risks).extracting(TripRiskEvent::type).containsExactly(TripRiskType.OFF_ROUTE);
    }

    @Test
    @DisplayName("멈춰 있는 동안 GPS가 3m씩 흔들려도(순간 속도 0.6m/s) 반경 안이면 정지 타이머를 유지한다")
    void gpsJitterKeepsStopTimer() {
        // 0.000027도 ≈ 3m. 5초마다 오가서 직전 위치 대비 순간 속도는 0.6m/s지만, 기준점 반경 20m는 벗어나지 않는다
        for (int i = 0; i <= 38; i++) {
            double lat = i % 2 == 0 ? 37.5475 : 37.547527;
            send(location(lat, 126.9648, 5f, T0.plusSeconds(5L * i)));
        }

        assertThat(risks).extracting(TripRiskEvent::type).containsExactly(TripRiskType.STOPPED);
    }

    @Test
    @DisplayName("전달 실패로 되돌리면 같은 상황의 다음 위치에서 OFF_ROUTE를 다시 판정한다")
    void undeliveredRiskIsDetectedAgain() {
        send(location(37.5465, 126.9648, 5f, T0));
        send(location(37.5480, 126.9658, 5f, T0.plusSeconds(20)));
        send(location(37.5481, 126.9658, 5f, T0.plusSeconds(25)));
        assertThat(risks).hasSize(1);

        service.markUndelivered(USER_ID, TRIP_ID, TripRiskType.OFF_ROUTE);
        send(location(37.5482, 126.9658, 5f, T0.plusSeconds(30)));

        assertThat(risks).extracting(TripRiskEvent::type)
                .containsExactly(TripRiskType.OFF_ROUTE, TripRiskType.OFF_ROUTE);
        assertThat(risks.get(1).eventId()).isNotEqualTo(risks.get(0).eventId());
    }

    @Test
    @DisplayName("반경 20m 안이라도 15m 구간을 1m/s로 계속 왕복하면 정지가 아니다 (정확도 2m)")
    void pacingInsideRadiusIsNotStopped() {
        // 0.000045도 ≈ 5m. 5초마다 5m씩 0 → 5 → 10 → 15 → 10 → 5 → 0m를 오간다 (기준점에서 최대 15m)
        double[] offsets = PACING_OFFSETS;
        for (int i = 0; i <= 38; i++) {
            send(location(37.5475 + offsets[i % offsets.length], 126.9648, 2f, T0.plusSeconds(5L * i)));
        }

        assertThat(risks).isEmpty();
    }

    @Test
    @DisplayName("정확도 5m(흔들림 기준 10m)여도 18m 구간을 5초에 6m씩 왕복하면 정지가 아니다")
    void pacingWithPoorAccuracyIsNotStopped() {
        // 직전 위치와만 비교하면 6m씩 움직임이 매번 기준(10m) 이하라 버려져 STOPPED가 된다.
        // 마지막으로 반영한 위치에서 10m 넘게 멀어질 때마다 거리를 더하므로 왕복 이동이 남는다
        double m = 0.000009;   // 위도 1m ≈ 0.000009도
        double[] offsets = {0, 6 * m, 12 * m, 18 * m, 12 * m, 6 * m};
        for (int i = 0; i <= 120; i++) {   // 10분
            send(location(37.5475 + offsets[i % offsets.length], 126.9648, 5f, T0.plusSeconds(5L * i)));
        }

        assertThat(risks).isEmpty();
    }

    @Test
    @DisplayName("10분 왕복한 뒤 멈추면 쌓인 이동거리와 상관없이 약 두 구간(360초) 안에 STOPPED를 판정한다")
    void stopAfterLongPacingIsDetectedQuickly() {
        int i = 0;
        for (; i < 120; i++) {   // 10분 왕복
            send(location(37.5475 + PACING_OFFSETS[i % PACING_OFFSETS.length], 126.9648, 2f, T0.plusSeconds(5L * i)));
        }
        assertThat(risks).isEmpty();

        LocalDateTime stoppedAt = T0.plusSeconds(5L * i);
        LocalDateTime detectedAt = null;
        for (; i < 120 + 90 && detectedAt == null; i++) {   // 이후 7분 30초 동안 제자리
            LocalDateTime at = T0.plusSeconds(5L * i);
            send(location(37.5475, 126.9648, 2f, at));
            if (!risks.isEmpty()) {
                detectedAt = at;
            }
        }

        assertThat(risks).extracting(TripRiskEvent::type).containsExactly(TripRiskType.STOPPED);
        assertThat(java.time.Duration.between(stoppedAt, detectedAt).toSeconds()).isLessThanOrEqualTo(360);
    }

    @Test
    @DisplayName("멈춰 있는데 GPS가 무작위로 흔들려도(표준편차 3m, accuracy 4.5m) 정지를 판정한다")
    void randomGpsNoiseStillDetectsStop() {
        Random random = new Random(42);
        double metersPerLat = 0.000009;
        double metersPerLng = 0.0000113;
        for (int i = 0; i <= 180; i++) {   // 5초 간격 15분
            double lat = 37.5475 + random.nextGaussian() * 3 * metersPerLat;
            double lng = 126.9648 + random.nextGaussian() * 3 * metersPerLng;
            send(location(lat, lng, 4.5f, T0.plusSeconds(5L * i)));
        }

        assertThat(risks).extracting(TripRiskEvent::type).containsExactly(TripRiskType.STOPPED);
    }

    @Test
    @DisplayName("DB 커밋이 실패하면 알림 완료 플래그를 되돌려 다음 위치에서 OFF_ROUTE를 다시 판정한다")
    void rollbackRestoresNotifiedFlag() {
        send(location(37.5465, 126.9648, 5f, T0));
        send(location(37.5480, 126.9658, 5f, T0.plusSeconds(20)));

        TransactionSynchronizationManager.initSynchronization();
        try {
            send(location(37.5481, 126.9658, 5f, T0.plusSeconds(25)));
            assertThat(store.find(TRIP_ID).orElseThrow().offRouteNotified()).isTrue();
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(store.find(TRIP_ID).orElseThrow().offRouteNotified()).isFalse();
        send(location(37.5482, 126.9658, 5f, T0.plusSeconds(30)));
        assertThat(risks).extracting(TripRiskEvent::type)
                .containsExactly(TripRiskType.OFF_ROUTE, TripRiskType.OFF_ROUTE);
    }

    @Test
    @DisplayName("커밋에 성공하면 알림 완료 플래그를 그대로 둔다")
    void commitKeepsNotifiedFlag() {
        send(location(37.5465, 126.9648, 5f, T0));
        send(location(37.5480, 126.9658, 5f, T0.plusSeconds(20)));

        TransactionSynchronizationManager.initSynchronization();
        try {
            send(location(37.5481, 126.9658, 5f, T0.plusSeconds(25)));
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(store.find(TRIP_ID).orElseThrow().offRouteNotified()).isTrue();
    }

    @Test
    @DisplayName("이벤트 ID에는 발생 시각을 밀리초까지 넣는다")
    void eventIdHasMillis() {
        send(location(37.5465, 126.9648, 5f, T0));
        send(location(37.5480, 126.9658, 5f, T0.plusSeconds(20)));
        send(location(37.5481, 126.9658, 5f, T0.plusSeconds(25).plusNanos(300_000_000)));

        long expectedMillis = T0.plusSeconds(25).plusNanos(300_000_000)
                .atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli();
        assertThat(risks).extracting(TripRiskEvent::eventId)
                .containsExactly("OFF_ROUTE:" + TRIP_ID + ":" + expectedMillis);
    }

    // 위치를 보내고, 판정된 위험은 risks에 모은다
    private TripLocationResponse send(TripLocationRequest request) {
        TripTrackingService.TrackingResult result = service.recordLocation(USER_ID, TRIP_ID, request);
        risks.addAll(result.risks());
        return result.response();
    }

    private TripLocationRequest location(double lat, double lng, Float accuracy, LocalDateTime at) {
        return new TripLocationRequest(BigDecimal.valueOf(lat), BigDecimal.valueOf(lng), accuracy, at);
    }

    private Trip trip() {
        Trip trip = Trip.builder()
                .userId(USER_ID)
                .originLat(new BigDecimal("37.5465"))
                .originLng(new BigDecimal("126.9648"))
                .destinationLat(new BigDecimal("37.5501"))
                .destinationLng(new BigDecimal("126.9648"))
                .build();
        ReflectionTestUtils.setField(trip, "id", TRIP_ID);
        return trip;
    }

    private static class InMemoryStore implements TripTrackingStore {
        private final Map<Long, TrackingState> states = new HashMap<>();

        @Override
        public Optional<TrackingState> find(Long tripId) {
            return Optional.ofNullable(states.get(tripId));
        }

        @Override
        public void save(Long tripId, TrackingState state) {
            states.put(tripId, state);
        }

        @Override
        public void delete(Long tripId) {
            states.remove(tripId);
        }
    }
}
