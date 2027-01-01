package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.client.TmapClient;
import com.solux31th.audiya.domain.route.dto.response.RouteSelectResponse;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.AccidentZoneRepository;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.service.TripService;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class RouteServiceSelectTest {

    private static final Long USER_ID = 1L;
    private static final Long TRIP_ID = 10L;

    @Mock
    private TripService tripService;
    @Mock
    private TmapClient tmapClient;
    @Mock
    private SafetyFacilityService safetyFacilityService;
    @Mock
    private AccidentZoneRepository accidentZoneRepository;
    @Mock
    private RouteRepository routeRepository;
    @Mock
    private RouteStore routeStore;

    private RouteService routeService;

    @BeforeEach
    void setUp() {
        routeService = new RouteService(tripService, tmapClient,
                new RouteScorer(25, 20, 50, 1.0, 0.5, 0.5, 1.0, 100, "보행,어린이"),
                new WaypointPicker(3, 300, 100), safetyFacilityService, accidentZoneRepository, routeRepository,
                routeStore, "10", 1.3);
    }

    @Test
    @DisplayName("경로를 선택하면 같은 귀가의 다른 경로는 선택이 풀린다")
    void selectRoute_success() {
        given(tripService.getOwnedTripForUpdate(USER_ID, TRIP_ID)).willReturn(trip());
        Route safe = route(31L, TRIP_ID, RouteType.SAFE);
        Route shortest = route(32L, TRIP_ID, RouteType.SHORTEST);
        shortest.select();
        given(routeRepository.findById(31L)).willReturn(Optional.of(safe));
        given(routeRepository.findByTripId(TRIP_ID)).willReturn(List.of(safe, shortest));

        RouteSelectResponse response = routeService.selectRoute(USER_ID, TRIP_ID, 31L);

        assertThat(response.routeId()).isEqualTo(31L);
        assertThat(safe.isSelected()).isTrue();
        assertThat(shortest.isSelected()).isFalse();
    }

    @Test
    @DisplayName("다른 귀가의 경로는 선택할 수 없다")
    void selectRoute_otherTrip() {
        given(tripService.getOwnedTripForUpdate(USER_ID, TRIP_ID)).willReturn(trip());
        given(routeRepository.findById(99L)).willReturn(Optional.of(route(99L, 77L, RouteType.SAFE)));

        assertThatThrownBy(() -> routeService.selectRoute(USER_ID, TRIP_ID, 99L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.ROUTE_NOT_IN_TRIP);
    }

    private Trip trip() {
        Trip trip = Trip.builder()
                .userId(USER_ID)
                .originLat(new BigDecimal("37.5465"))
                .originLng(new BigDecimal("126.9648"))
                .destinationLat(new BigDecimal("37.5571"))
                .destinationLng(new BigDecimal("126.9450"))
                .build();
        ReflectionTestUtils.setField(trip, "id", TRIP_ID);
        return trip;
    }

    private Route route(Long id, Long tripId, RouteType type) {
        Route route = Route.builder().tripId(tripId).routeType(type).build();
        ReflectionTestUtils.setField(route, "id", id);
        return route;
    }
}
