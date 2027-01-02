package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.service.AiCallService;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.dto.request.TripEndRequest;
import com.solux31th.audiya.domain.trip.dto.response.TripDetailResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripEndResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripListResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripStartResponse;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripEndType;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.event.TripArrivedEvent;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.repository.TripReportRepository;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

// 귀가 시작·종료·목록·상세
@ExtendWith(MockitoExtension.class)
class TripLifecycleServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long TRIP_ID = 10L;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private RouteRepository routeRepository;

    @Mock
    private TripReportRepository tripReportRepository;

    @Mock
    private AiCallService aiCallService;

    @Mock
    private TripReportCalculator tripReportCalculator;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TripService tripService;

    @Test
    @DisplayName("존재하지 않는 귀가는 TRIP_NOT_FOUND")
    void startTrip_whenNotFound() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.startTrip(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_FOUND);
    }

    @Test
    @DisplayName("다른 사용자의 귀가는 TRIP_ACCESS_DENIED")
    void startTrip_whenOtherUser() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(OTHER_USER_ID)));

        assertThatThrownBy(() -> tripService.startTrip(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_ACCESS_DENIED);
    }

    @Test
    @DisplayName("READY 귀가를 시작하면 IN_PROGRESS가 되고 시작 시각이 기록된다")
    void startTrip_success() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));
        Route route = Route.builder().tripId(TRIP_ID).routeType(RouteType.SAFE).build();
        ReflectionTestUtils.setField(route, "id", 31L);
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.of(route));

        TripStartResponse response = tripService.startTrip(USER_ID, TRIP_ID);

        assertThat(response.status()).isEqualTo(TripStatus.IN_PROGRESS);
        assertThat(response.routeId()).isEqualTo(31L);
        assertThat(response.startedAt()).isNotNull();
    }

    @Test
    @DisplayName("경로를 선택하지 않으면 시작할 수 없다")
    void startTrip_withoutRoute() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.startTrip(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.ROUTE_NOT_SELECTED);
    }

    @Test
    @DisplayName("이미 시작한 귀가는 다시 시작할 수 없다")
    void startTrip_whenAlreadyStarted() {
        Trip trip = trip(USER_ID);
        trip.start(LocalDateTime.now());
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip));

        assertThatThrownBy(() -> tripService.startTrip(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_READY);
    }

    @Test
    @DisplayName("시작하지 않은 귀가를 도착 처리하면 TRIP_NOT_IN_PROGRESS")
    void endTrip_completeBeforeStart() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));

        assertThatThrownBy(() -> tripService.endTrip(USER_ID, TRIP_ID, new TripEndRequest(TripEndType.COMPLETED)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_IN_PROGRESS);
    }

    @Test
    @DisplayName("진행 중인 귀가를 도착 처리하면 COMPLETED가 되고 리포트가 생성된다")
    void endTrip_complete() {
        Trip trip = trip(USER_ID);
        trip.start(LocalDateTime.now().minusMinutes(15));
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip));
        given(tripReportCalculator.calculate(trip)).willReturn(
                TripReport.builder().tripId(TRIP_ID).totalDuration(900).arrivedAt(LocalDateTime.now()).build());
        given(tripReportRepository.save(any(TripReport.class))).willAnswer(invocation -> {
            TripReport saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 7L);
            return saved;
        });

        TripEndResponse response = tripService.endTrip(USER_ID, TRIP_ID, new TripEndRequest(TripEndType.COMPLETED));

        assertThat(response.status()).isEqualTo(TripStatus.COMPLETED);
        assertThat(response.tripReportId()).isEqualTo(7L);
        assertThat(response.endedAt()).isNotNull();
        verify(aiCallService).endConnectedSessions(TRIP_ID, AiCallEndReason.TRIP_END);
        ArgumentCaptor<TripArrivedEvent> captor = ArgumentCaptor.forClass(TripArrivedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().tripReportId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("리포트가 없는 귀가는 TRIP_REPORT_NOT_FOUND")
    void getReport_whenMissing() {
        given(tripRepository.findById(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));
        given(tripReportRepository.findByTripId(TRIP_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.getReport(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_REPORT_NOT_FOUND);
    }

    @Test
    @DisplayName("READY 귀가를 취소하면 리포트 없이 CANCELLED가 된다")
    void endTrip_cancel() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));

        TripEndResponse response = tripService.endTrip(USER_ID, TRIP_ID, new TripEndRequest(TripEndType.CANCELLED));

        assertThat(response.status()).isEqualTo(TripStatus.CANCELLED);
        assertThat(response.tripReportId()).isNull();
        verify(tripReportRepository, never()).save(any());
        verify(aiCallService).endConnectedSessions(TRIP_ID, AiCallEndReason.TRIP_END);
    }

    @Test
    @DisplayName("이미 종료된 귀가는 다시 종료할 수 없다")
    void endTrip_whenAlreadyEnded() {
        Trip trip = trip(USER_ID);
        trip.cancel(LocalDateTime.now());
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip));

        assertThatThrownBy(() -> tripService.endTrip(USER_ID, TRIP_ID, new TripEndRequest(TripEndType.CANCELLED)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_ALREADY_ENDED);
    }

    @Test
    @DisplayName("귀가 기록 목록은 리포트의 거리·시간을 함께 돌려준다")
    void getTrips_withReports() {
        Trip trip = trip(USER_ID);
        Pageable pageable = PageRequest.of(0, 10);
        given(tripRepository.findByUserIdAndDeletedAtIsNull(eq(USER_ID), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(trip), pageable, 1));
        TripReport report = TripReport.builder().tripId(TRIP_ID).totalDistance(1240).totalDuration(782).build();
        given(tripReportRepository.findByTripIdIn(anyCollection())).willReturn(List.of(report));

        TripListResponse response = tripService.getTrips(USER_ID, 0, 10);

        assertThat(response.trips()).hasSize(1);
        assertThat(response.trips().get(0).totalDistance()).isEqualTo(1240);
        assertThat(response.totalElements()).isEqualTo(1);
        assertThat(response.hasNext()).isFalse();
    }

    @Test
    @DisplayName("귀가 상세는 선택 경로와 리포트가 없으면 null로 돌려준다")
    void getTrip_withoutRouteAndReport() {
        given(tripRepository.findById(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.empty());
        given(tripReportRepository.findByTripId(TRIP_ID)).willReturn(Optional.empty());

        TripDetailResponse response = tripService.getTrip(USER_ID, TRIP_ID);

        assertThat(response.tripId()).isEqualTo(TRIP_ID);
        assertThat(response.route()).isNull();
        assertThat(response.report()).isNull();
    }

    @Test
    @DisplayName("시작·종료는 잠금 조회를 쓰고, 상세 조회는 잠금 없이 조회한다")
    void lockOnlyForStateChange() {
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip(USER_ID)));
        Route route = Route.builder().tripId(TRIP_ID).routeType(RouteType.SAFE).build();
        ReflectionTestUtils.setField(route, "id", 31L);
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.of(route));

        tripService.startTrip(USER_ID, TRIP_ID);

        verify(tripRepository).findByIdForUpdate(TRIP_ID);
        verify(tripRepository, never()).findById(any());
    }

    @Test
    @DisplayName("먼저 도착 처리된 귀가에 뒤늦은 취소가 오면 TRIP_ALREADY_ENDED")
    void endTrip_cancelAfterComplete() {
        Trip trip = trip(USER_ID);
        trip.start(LocalDateTime.now().minusMinutes(10));
        trip.complete(LocalDateTime.now());
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip));

        assertThatThrownBy(() -> tripService.endTrip(USER_ID, TRIP_ID, new TripEndRequest(TripEndType.CANCELLED)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_ALREADY_ENDED);
        verify(tripReportRepository, never()).save(any());
    }

    @Test
    @DisplayName("먼저 취소된 귀가에 뒤늦은 시작이 오면 TRIP_NOT_READY")
    void startTrip_afterCancel() {
        Trip trip = trip(USER_ID);
        trip.cancel(LocalDateTime.now());
        given(tripRepository.findByIdForUpdate(TRIP_ID)).willReturn(Optional.of(trip));

        assertThatThrownBy(() -> tripService.startTrip(USER_ID, TRIP_ID))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(TripErrorCode.TRIP_NOT_READY);
    }

    private Trip trip(Long userId) {
        Trip trip = Trip.builder()
                .userId(userId)
                .originName("숙명여대 정문")
                .originLat(new BigDecimal("37.5465"))
                .originLng(new BigDecimal("126.9648"))
                .destinationName("우리집")
                .destinationLat(new BigDecimal("37.5571"))
                .destinationLng(new BigDecimal("126.9450"))
                .build();
        ReflectionTestUtils.setField(trip, "id", TRIP_ID);
        return trip;
    }
}
