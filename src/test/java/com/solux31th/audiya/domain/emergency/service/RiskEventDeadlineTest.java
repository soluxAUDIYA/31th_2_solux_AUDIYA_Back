package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.LockTimeoutException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RiskEventDeadlineTest {

    @Test
    void lockedTripDoesNotBlockOtherDeadlineAndRetriesOnNextRun() {
        EntityManager em = mock();
        EmergencyEventRepository events = mock();
        EmergencyEventLogRepository logs = mock();
        SosNotificationService notifications = mock();
        AutoSosReadiness readiness = mock();
        when(readiness.status()).thenReturn(AutoSosReadiness.Status.DISABLED);
        RiskEventService service = new RiskEventService(em, mock(), events, logs, mock(), notifications, mock(), mock(), mock(), readiness);
        EmergencyDeadlineScheduler scheduler = new EmergencyDeadlineScheduler(events, service);

        var first = deadline(1L, 11L);
        var second = deadline(2L, 12L);
        var now = Instant.now().minusSeconds(30);
        var firstEvent = EmergencyEvent.watch(11L, "STOPPED", now, now, 15);
        var secondEvent = EmergencyEvent.watch(12L, "STOPPED", now, now, 15);
        var lockHints = Map.<String, Object>of("jakarta.persistence.lock.timeout", 0);

        when(events.findPendingDeadlines(eq(EmergencyEvent.Status.WATCH), any(), any()))
                .thenReturn(List.of(first, second), List.of(first));
        when(em.find(Trip.class, 11L, LockModeType.PESSIMISTIC_WRITE, lockHints))
                .thenThrow(new LockTimeoutException()).thenReturn(Trip.builder().userId(21L).build());
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE, lockHints))
                .thenReturn(Trip.builder().userId(22L).build());
        when(events.findById(1L)).thenReturn(Optional.of(firstEvent));
        when(events.findById(2L)).thenReturn(Optional.of(secondEvent));
        when(notifications.prepare(anyLong(), any())).thenReturn("UNAVAILABLE");

        scheduler.processDeadlines();
        assertThat(firstEvent.getStatus()).isEqualTo(EmergencyEvent.Status.WATCH);
        assertThat(secondEvent.getStatus()).isEqualTo(EmergencyEvent.Status.ESCALATED);
        verify(notifications).prepare(22L, secondEvent);
        verify(notifications, never()).prepare(21L, firstEvent);

        scheduler.processDeadlines();
        assertThat(firstEvent.getStatus()).isEqualTo(EmergencyEvent.Status.ESCALATED);
        verify(notifications).prepare(21L, firstEvent);
        verify(notifications, times(1)).prepare(22L, secondEvent);
        verifyNoInteractions(readiness);
    }

    private EmergencyEventRepository.Deadline deadline(Long id, Long tripId) {
        var deadline = mock(EmergencyEventRepository.Deadline.class);
        when(deadline.getId()).thenReturn(id);
        when(deadline.getTripId()).thenReturn(tripId);
        return deadline;
    }
}
