package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.service.SafetyFacilityService;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripLocation;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.repository.TripLocationRepository;
import com.solux31th.audiya.domain.trip.tracking.TrackingPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class TripReportCalculatorTest {

    private static final Long TRIP_ID = 10L;
    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 16, 22, 0, 0);

    @Mock
    private TripLocationRepository tripLocationRepository;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private SafetyFacilityService safetyFacilityService;

    private TripReportCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new TripReportCalculator(tripLocationRepository, routeRepository, safetyFacilityService,
                new TrackingPolicy(50, 2, 25, 10, 20, 0.5, 180, 50, 1.1, 300, 3, 4), 20, 50);
    }

    @Test
    @DisplayName("위치 기록으로 이동 거리와 통과 시설 수를 계산하고, 정확도가 나쁜 위치는 뺀다")
    void calculateFromTrail() {
        Trip trip = completedTrip();
        // 약 100m 북쪽으로 이동 (15초 간격). 가운데 하나는 정확도가 나빠 제외된다
        given(tripLocationRepository.findByTripIdOrderByRecordedAtAscIdAsc(TRIP_ID)).willReturn(List.of(
                location(37.5465, 126.9648, 5f, T0),
                location(37.5470, 126.9700, 200f, T0.plusSeconds(15)),
                location(37.54695, 126.9648, 5f, T0.plusSeconds(30)),
                location(37.5474, 126.9648, 5f, T0.plusSeconds(45))));
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.empty());
        given(safetyFacilityService.findInBox(any(), isNull())).willReturn(List.of(
                facility(1L, FacilityType.STREETLIGHT, 37.5467, 126.96481),
                facility(2L, FacilityType.STREETLIGHT, 37.5472, 126.96481),
                facility(3L, FacilityType.CCTV, 37.5470, 126.9649),
                facility(4L, FacilityType.CCTV, 37.5600, 126.9648)));

        TripReport report = calculator.calculate(trip);

        assertThat(report.getTotalDistance()).isBetween(98, 102);
        assertThat(report.getTotalDuration()).isEqualTo(900);
        assertThat(report.getPassedLightCount()).isEqualTo(2);
        assertThat(report.getPassedCctvCount()).isEqualTo(1);
        assertThat(report.getArrivedAt()).isEqualTo(trip.getEndedAt());
    }

    @Test
    @DisplayName("위치 기록이 부족하면 선택 경로 거리를 쓴다")
    void fallbackToRoute() {
        Trip trip = completedTrip();
        given(tripLocationRepository.findByTripIdOrderByRecordedAtAscIdAsc(TRIP_ID)).willReturn(List.of());
        Route route = Route.builder().tripId(TRIP_ID).routeType(RouteType.SAFE).totalDistance(1100)
                .path("[[126.9648,37.5465],[126.9648,37.5474]]").build();
        given(routeRepository.findByTripIdAndSelectedTrue(TRIP_ID)).willReturn(Optional.of(route));
        given(safetyFacilityService.findInBox(any(), isNull())).willReturn(List.of());

        TripReport report = calculator.calculate(trip);

        assertThat(report.getTotalDistance()).isEqualTo(1100);
        assertThat(report.getPassedCctvCount()).isZero();
    }

    private Trip completedTrip() {
        Trip trip = Trip.builder()
                .userId(1L)
                .originLat(new BigDecimal("37.5465"))
                .originLng(new BigDecimal("126.9648"))
                .destinationLat(new BigDecimal("37.5474"))
                .destinationLng(new BigDecimal("126.9648"))
                .build();
        ReflectionTestUtils.setField(trip, "id", TRIP_ID);
        trip.start(T0);
        trip.complete(T0.plusMinutes(15));
        return trip;
    }

    private TripLocation location(double lat, double lng, Float accuracy, LocalDateTime at) {
        return TripLocation.builder()
                .tripId(TRIP_ID)
                .latitude(BigDecimal.valueOf(lat))
                .longitude(BigDecimal.valueOf(lng))
                .accuracy(accuracy)
                .recordedAt(at)
                .build();
    }

    private SafetyFacility facility(Long id, FacilityType type, double lat, double lng) {
        SafetyFacility facility = SafetyFacility.builder()
                .facilityType(type)
                .latitude(BigDecimal.valueOf(lat))
                .longitude(BigDecimal.valueOf(lng))
                .build();
        ReflectionTestUtils.setField(facility, "id", id);
        return facility;
    }
}
