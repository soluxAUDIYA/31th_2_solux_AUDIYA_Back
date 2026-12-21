package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.emergency.service.EmergencySnapshot;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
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
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(events, logs);
    }

    @Test
    void skipsCurrentCursorAndResyncsUnknownCursor() {
        givenTrip();
        when(logs.latestLogId(12L)).thenReturn(15L);
        assertThat(service.streamUpdate(7L, 12L, "12:15")).isEmpty();
        verifyNoInteractions(events);
        var snapshot = service.streamUpdate(7L, 12L, "99:15").orElseThrow();
        assertThat(snapshot.id()).isEqualTo("12:15");
        assertThat(snapshot.state().state()).isEqualTo("NORMAL");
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
