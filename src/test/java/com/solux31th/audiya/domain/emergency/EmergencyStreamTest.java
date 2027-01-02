package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import org.springframework.test.util.ReflectionTestUtils;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.emergency.service.EmergencySnapshot;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EmergencyStreamTest {

    private final TripRepository trips = mock(TripRepository.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final EmergencyEventLogRepository logs = mock(EmergencyEventLogRepository.class);
    private final EmergencyService service = new EmergencyService(trips, events, logs);

    @Test
    void checksOwnerBeforeComparingCursor() {
        givenTrip();
        assertThatThrownBy(() -> service.streamUpdate(9L, 12L, "12:0"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.NOT_FOUND));
        verifyNoInteractions(events, logs);
    }

    @Test
    void skipsCurrentCursorAndResyncsUnknownCursor() {
        givenTrip();
        when(logs.logCount(12L)).thenReturn(15L);
        assertThat(service.streamUpdate(7L, 12L, "12:15")).isEmpty();
        verifyNoInteractions(events);
        var snapshot = service.streamUpdate(7L, 12L, "99:15").orElseThrow();
        assertThat(snapshot.id()).isEqualTo("12:15");
        assertThat(snapshot.state().state()).isEqualTo("NORMAL");
    }

    @Test
    void lateCommittedLowerIdResultChangesCursorAndResyncs() {
        givenTrip();
        var now = Instant.now();
        var event = EmergencyEvent.manualSos(12L, now);
        ReflectionTestUtils.setField(event, "id", 41L);
        when(events.findFirstByTripIdAndStatusInOrderByIdDesc(12L,
                List.of(EmergencyEvent.Status.WATCH, EmergencyEvent.Status.ESCALATED))).thenReturn(Optional.of(event));
        var queued = EmergencyEventLog.record(41L, "SMS_QUEUED", "ESCALATED", "queued", now, null);
        var sent = EmergencyEventLog.record(41L, "SMS_SENT", "ESCALATED", "sent", now.plusSeconds(1), null);
        var risk = EmergencyEventLog.record(41L, "OFF_ROUTE", "ESCALATED", "risk", now.plusSeconds(2), null);
        ReflectionTestUtils.setField(queued, "id", 10L);
        ReflectionTestUtils.setField(sent, "id", 11L);
        ReflectionTestUtils.setField(risk, "id", 12L);
        when(logs.logCount(12L)).thenReturn(2L, 3L, 3L);
        when(logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(41L))
                .thenReturn(List.of(queued, risk), List.of(queued, sent, risk));
        var first = service.streamUpdate(7L, 12L, null).orElseThrow();
        assertThat(first.state().notificationStatus()).isEqualTo("QUEUED");
        var update = service.streamUpdate(7L, 12L, first.id()).orElseThrow();
        assertThat(update.state().notificationStatus()).isEqualTo("SENT");
        assertThat(update.eventsSince(first)).containsExactly("NOTIFICATION_UPDATED");
        assertThat(service.streamUpdate(7L, 12L, first.id()).orElseThrow().state().notificationStatus()).isEqualTo("SENT");
    }

    @Test
    void tripEndOverridesUnchangedLog() {
        Trip trip = givenTrip();
        when(trip.getStatus()).thenReturn(TripStatus.CANCELLED);
        var end = service.streamUpdate(7L, 12L, "12:0").orElseThrow();
        assertThat(end.eventsSince(null)).containsExactly("TRIP_ENDED");
    }

    @Test
    void reportsNotificationChangeAtSameEventVersion() {
        var pending = escalated("12:10", "PENDING");
        var sent = escalated("12:11", "SENT");
        assertThat(pending.eventsSince(null)).containsExactly("ESCALATED", "NOTIFICATION_UPDATED");
        assertThat(sent.eventsSince(pending)).containsExactly("NOTIFICATION_UPDATED");
    }

    @Test
    void distinguishesCheckInAndCountdownWithSameDeadline() {
        var pending = watch("12:1", "PENDING", List.of("OFF_ROUTE"));
        var repeated = watch("12:2", "PENDING", List.of("OFF_ROUTE"));
        var stopped = watch("12:3", "PENDING", List.of("OFF_ROUTE", "STOPPED"));
        var countdown = watch("12:4", "NO_RESPONSE", List.of("OFF_ROUTE", "STOPPED"));

        assertThat(pending.eventsSince(null)).containsExactly("CHECK_IN");
        assertThat(repeated.eventsSince(pending)).isEmpty();
        assertThat(stopped.eventsSince(repeated)).containsExactly("SYNC");
        assertThat(countdown.eventsSince(stopped)).containsExactly("COUNTDOWN_STARTED");
        assertThat(countdown.eventsSince(null)).containsExactly("COUNTDOWN_STARTED");
        assertThat(escalated("12:5", "QUEUED").eventsSince(countdown))
                .containsExactly("ESCALATED", "NOTIFICATION_UPDATED");
    }

    @Test
    void retryWithoutNotificationChangeDoesNotSendUpdate() {
        assertThat(escalated("12:12", "SENT").eventsSince(escalated("12:11", "SENT"))).isEmpty();
    }

    private EmergencySnapshot watch(String id, String status, List<String> triggers) {
        return new EmergencySnapshot(id, new EmergencyStateResponse(12L, 41L, "WATCH", 3L,
                status, Instant.EPOCH, Instant.EPOCH.plusSeconds(25), Instant.now(),
                triggers, "NOT_REQUESTED"), false);
    }

    private Trip givenTrip() {
        Trip trip = mock(Trip.class);
        when(trip.getUserId()).thenReturn(7L);
        when(trips.findById(12L)).thenReturn(Optional.of(trip));
        return trip;
    }

    private EmergencySnapshot escalated(String id, String status) {
        return new EmergencySnapshot(id, new EmergencyStateResponse(12L, 41L, "ESCALATED", 3L,
                null, null, null, Instant.now(), List.of("MANUAL_SOS"), status), false);
    }
}
