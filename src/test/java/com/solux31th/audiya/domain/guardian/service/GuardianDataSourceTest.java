package com.solux31th.audiya.domain.guardian.service;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.guardian.repository.GuardianLocationRepository;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.entity.TripLocation;
import com.solux31th.audiya.domain.trip.repository.TripReportRepository;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GuardianDataSourceTest {
    private final TripRepository trips = mock(TripRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final EmergencyEventLogRepository logs = mock(EmergencyEventLogRepository.class);
    private final GuardianLocationRepository locations = mock(GuardianLocationRepository.class);
    private final TripReportRepository reports = mock(TripReportRepository.class);
    private final RouteRepository routes = mock(RouteRepository.class);
    private final GuardianDataSource source = new GuardianDataSource(trips, users, events, logs, locations, reports, routes, new ObjectMapper());
    private final ZoneId zone = ZoneId.systemDefault();
    private final Instant now = Instant.parse("2026-12-20T12:00:00Z");
    private final LocalDateTime local = LocalDateTime.ofInstant(now, zone);
    private final GuardianAccessToken sos = GuardianAccessToken.emergency("hash", 1L, 10L, 2L, "01000000000", now.plusSeconds(3600));
    private GuardianAccessToken report;
    private Trip trip;
    private EmergencyEvent event;

    @BeforeEach
    void setUp() {
        trip = Trip.builder().userId(3L).build();
        ReflectionTestUtils.setField(trip, "id", 1L);
        trip.start(local.minusMinutes(20));
        User user = mock(User.class);
        when(user.getName()).thenReturn("Test User");
        when(user.getPhoneNumber()).thenReturn("01000000003");
        when(trips.findById(1L)).thenReturn(Optional.of(trip));
        when(users.findById(3L)).thenReturn(Optional.of(user));
        event = EmergencyEvent.manualSos(1L, now);
        ReflectionTestUtils.setField(event, "id", 10L);
        when(events.findById(10L)).thenReturn(Optional.of(event));
        report = new GuardianAccessToken();
        ReflectionTestUtils.setField(report, "purpose", "TRIP_REPORT");
        ReflectionTestUtils.setField(report, "tripId", 1L);
    }

    private EmergencyEventLog log(long id, String type) {
        EmergencyEventLog entry = EmergencyEventLog.record(10L, type, "WATCH", "key-" + id, now, "{\"private\":true}");
        ReflectionTestUtils.setField(entry, "id", id);
        return entry;
    }

    @Test
    void sosSummaryAndSituationUseOnlyEventHistoryAndRecordedLocation() {
        when(logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(10L))
                .thenReturn(List.of(log(20, "CHECK_IN"), log(21, "NO_RESPONSE"), log(22, "OFF_ROUTE")));
        when(locations.findLatest(eq(1L), any(LocalDateTime.class))).thenReturn(Optional.of(
                TripLocation.builder().tripId(1L).latitude(new BigDecimal("37.5")).longitude(new BigDecimal("127.0"))
                        .recordedAt(local).build()));
        var summary = source.getCurrentAlert(sos);
        assertThat(summary.notificationType()).isEqualTo("SOS");
        assertThat(summary.emergency().triggerTypes()).containsExactly("MANUAL_SOS", "OFF_ROUTE");
        assertThat(summary.emergency().checkInStatus()).isEqualTo("NO_RESPONSE");
        assertThat(summary.location().recordedAt()).isEqualTo(now);
        assertThat(summary.location().locationStatus()).isEqualTo("UNKNOWN");
        var first = source.getSituation(sos, null, 2);
        assertThat(first.timeline()).extracting("id").containsExactly(20L, 21L);
        assertThat(first.nextCursor()).isNotBlank();
        var next = source.getSituation(sos, first.nextCursor(), 2);
        assertThat(next.timeline()).extracting("id").containsExactly(22L);
        assertThat(next.nextCursor()).isNull();
        assertThat(new ObjectMapper().writeValueAsString(first)).doesNotContain("private");
        verifyNoInteractions(reports, routes);
    }

    @Test
    void rejectsInvalidCursorAndWrongPurpose() {
        when(logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(10L)).thenReturn(List.of(log(20, "CHECK_IN")));
        assertThatThrownBy(() -> source.getSituation(sos, "OTk6MjA", 1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> source.getSituation(sos, null, 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> source.getSituation(report, null, 1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> source.getReport(sos)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsEventFromAnotherTrip() {
        when(events.findById(10L)).thenReturn(Optional.of(EmergencyEvent.manualSos(99L, now)));
        assertThatThrownBy(() -> source.getCurrentAlert(sos)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(logs, locations);
    }

    @Test
    void resolvedEventDoesNotExposeLaterLocation() {
        event.endWithTrip(now.plusSeconds(60));
        trip.complete(local.plusMinutes(10));
        var response = source.getSituation(sos, null, 10);
        assertThat(response.emergency().state()).isEqualTo("RESOLVED");
        assertThat(response.emergency().resolutionReason()).isEqualTo("TRIP_END");
        assertThat(response.location()).isNull();
        verify(locations).findLatest(1L, local.plusMinutes(1));
    }

    @Test
    void reportPendingNotCompletedAndNotFound() {
        assertThat(source.getReport(report).status()).isEqualTo(GuardianReportSource.Status.NOT_COMPLETED);
        trip.complete(local);
        assertThat(source.getReport(report).status()).isEqualTo(GuardianReportSource.Status.PENDING);
        when(trips.findById(1L)).thenReturn(Optional.empty());
        assertThat(source.getReport(report).status()).isEqualTo(GuardianReportSource.Status.NOT_FOUND);
    }

    @Test
    void completedReportUsesStoredValuesAndSelectedRouteWithoutInventingMetrics() {
        trip.complete(local);
        when(reports.findByTripId(1L)).thenReturn(Optional.of(TripReport.builder().tripId(1L)
                .totalDuration(1200).totalDistance(1600).arrivedAt(local).build()));
        when(routes.findByTripIdAndSelectedTrue(1L)).thenReturn(Optional.of(Route.builder()
                .path("[[127.0,37.5],[127.01,37.51]]").build()));
        var result = source.getReport(report);
        assertThat(result.status()).isEqualTo(GuardianReportSource.Status.READY);
        var data = result.report();
        assertThat(data.arrivedAt()).isEqualTo(now);
        assertThat(data.report().totalDuration()).isEqualTo(1200L);
        assertThat(data.report().totalDistance()).isEqualTo(1600L);
        assertThat(data.report().passedCctvCount()).isNull();
        assertThat(data.report().passedLightCount()).isNull();
        assertThat(data.route().pathType()).isEqualTo("SELECTED");
        assertThat(data.route().path()).hasSize(2);
        assertThat(data.arrivalLocation()).isNull();
        assertThat(data.completionMessage()).isNull();
        var summary = source.getCurrentAlert(report);
        assertThat(summary.notificationType()).isEqualTo("ARRIVAL");
        assertThat(summary.emergency()).isNull();
        assertThat(summary.availableViews()).containsExactly("REPORT");
        verifyNoInteractions(events, logs);
    }

    @Test
    void arrivalAndRecordedLocationMatchTripStorageZoneInUtcAndSeoul() {
        TimeZone previous = TimeZone.getDefault();
        try {
            trip.complete(local);
            for (String zone : List.of("UTC", "Asia/Seoul")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                LocalDateTime stored = LocalDateTime.ofInstant(now, ZoneId.systemDefault());
                ReflectionTestUtils.setField(trip, "endedAt", stored);
                when(reports.findByTripId(1L)).thenReturn(Optional.of(TripReport.builder().tripId(1L)
                        .arrivedAt(stored).build()));
                when(locations.findLatest(eq(1L), any(LocalDateTime.class))).thenReturn(Optional.of(
                        TripLocation.builder().tripId(1L).latitude(BigDecimal.ONE).longitude(BigDecimal.ONE)
                                .recordedAt(stored).build()));
                assertThat(source.getReport(report).report().arrivedAt()).isEqualTo(now);
                assertThat(source.getCurrentAlert(report).location().recordedAt()).isEqualTo(now);
            }
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    void malformedOrMissingRouteDoesNotFabricatePath() {
        trip.complete(local);
        when(reports.findByTripId(1L)).thenReturn(Optional.of(TripReport.builder().tripId(1L).build()));
        for (String path : List.of("not json", "[]", "[[181,37],[127,37]]", "[[127,37],[127,\"x\"]]")) {
            when(routes.findByTripIdAndSelectedTrue(1L)).thenReturn(Optional.of(Route.builder().path(path).build()));
            var data = source.getReport(report).report();
            assertThat(data.route()).isNull();
            assertThat(data.dataStatus().route()).isEqualTo("NOT_PROVIDED");
        }
        when(routes.findByTripIdAndSelectedTrue(1L)).thenReturn(Optional.empty());
        assertThat(source.getReport(report).report().route()).isNull();
    }
}
