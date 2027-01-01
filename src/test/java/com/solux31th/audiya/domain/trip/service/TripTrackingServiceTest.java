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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
    private static final List<GeoPoint> PATH = List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.5501, 126.9648));

    @Mock
    private TripService tripService;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private TripLocationRepository tripLocationRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final InMemoryStore store = new InMemoryStore();
    private TripTrackingService service;

    @BeforeEach
    void setUp() {
        TrackingPolicy policy = new TrackingPolicy(50, 2, 25, 10, 20, 0.5, 180, 50, 1.1);
        service = new TripTrackingService(tripService, routeRepository, tripLocationRepository, store, policy,
                eventPublisher);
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
        TripLocationResponse response = service.recordLocation(USER_ID, TRIP_ID, location(37.5483, 126.9648, 5f, T0));

        assertThat(response.offRoute()).isFalse();
        assertThat(response.remainingDistance()).isBetween(195, 205);
        assertThat(response.etaSeconds()).isBetween(175, 185);
    }

    @Test
    @DisplayName("경로에서 50m 넘게 떨어진 위치가 연속 2번이면 OFF_ROUTE 이벤트를 한 번만 발행한다")
    void offRoute() {
        // 경도 0.0008 ≈ 70m 동쪽
        for (int i = 0; i < 4; i++) {
            service.recordLocation(USER_ID, TRIP_ID, location(37.5470 + i * 0.0002, 126.9656, 5f, T0.plusSeconds(15L * i)));
        }

        ArgumentCaptor<TripRiskEvent> captor = ArgumentCaptor.forClass(TripRiskEvent.class);
        verify(eventPublisher, times(1)).publishEvent(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(TripRiskType.OFF_ROUTE);
        assertThat(captor.getValue().eventId()).startsWith("OFF_ROUTE:" + TRIP_ID + ":");
        assertThat(captor.getValue().eventId().length()).isLessThanOrEqualTo(95);
        assertThat(captor.getValue().reason()).contains("경로에서").contains("연속 2회");
        assertThat(captor.getValue().occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("반경 20m 안에서 0.5m/s 미만으로 180초 넘게 머물면 STOPPED 이벤트를 발행한다")
    void stopped() {
        service.recordLocation(USER_ID, TRIP_ID, location(37.5475, 126.9648, 5f, T0));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5475, 126.9648, 5f, T0.plusSeconds(60)));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5475, 126.9648, 5f, T0.plusSeconds(120)));
        verify(eventPublisher, never()).publishEvent(any(TripRiskEvent.class));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5475, 126.9648, 5f, T0.plusSeconds(185)));

        ArgumentCaptor<TripRiskEvent> captor = ArgumentCaptor.forClass(TripRiskEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(TripRiskType.STOPPED);
        assertThat(captor.getValue().reason()).contains("정지");
    }

    @Test
    @DisplayName("accuracy가 나쁘면 이탈 기준이 accuracy × 2로 늘어나 70m 벗어나도 이탈이 아니다")
    void inaccurateLocationUsesWiderThreshold() {
        for (int i = 0; i < 4; i++) {
            service.recordLocation(USER_ID, TRIP_ID, location(37.5470, 126.9656, 120f, T0.plusSeconds(15L * i)));
        }

        verify(tripLocationRepository, times(4)).save(any());
        verify(eventPublisher, never()).publishEvent(any(TripRiskEvent.class));
    }

    @Test
    @DisplayName("accuracy 30m면 기준이 60m라서 70m 벗어난 위치는 이탈로 센다")
    void accuracy30UsesSixtyMeters() {
        service.recordLocation(USER_ID, TRIP_ID, location(37.5470, 126.9656, 30f, T0));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5472, 126.9656, 30f, T0.plusSeconds(5)));

        verify(eventPublisher, times(1)).publishEvent(any(TripRiskEvent.class));
    }

    @Test
    @DisplayName("한 번이라도 기준 안으로 돌아오면 이탈 횟수가 0으로 리셋된다")
    void resetWhenBackOnRoute() {
        service.recordLocation(USER_ID, TRIP_ID, location(37.5470, 126.9656, 5f, T0));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5472, 126.9648, 5f, T0.plusSeconds(15)));
        service.recordLocation(USER_ID, TRIP_ID, location(37.5474, 126.9656, 5f, T0.plusSeconds(30)));

        verify(eventPublisher, never()).publishEvent(any(TripRiskEvent.class));
    }

    @Test
    @DisplayName("진행 중이 아닌 귀가에는 위치를 보낼 수 없다")
    void notInProgress() {
        given(tripService.getOwnedTripForUpdate(USER_ID, TRIP_ID)).willReturn(trip());

        assertThatThrownBy(() -> service.recordLocation(USER_ID, TRIP_ID, location(37.5470, 126.9648, 5f, T0)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_IN_PROGRESS);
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
