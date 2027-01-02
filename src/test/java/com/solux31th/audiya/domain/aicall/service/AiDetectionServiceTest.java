package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.dto.request.AiDetectionRequest;
import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiDetectionEvent;
import com.solux31th.audiya.domain.aicall.entity.AiDetectionType;
import com.solux31th.audiya.domain.aicall.exception.AiCallErrorCode;
import com.solux31th.audiya.domain.aicall.repository.AiCallSessionRepository;
import com.solux31th.audiya.domain.aicall.repository.AiDetectionEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiDetectionServiceTest {

    private final AiDetectionEventRepository events = mock(AiDetectionEventRepository.class);
    private final AiCallSessionRepository sessions = mock(AiCallSessionRepository.class);
    private final TripRepository trips = mock(TripRepository.class);
    private final AiDetectionService service = new AiDetectionService(events, sessions, trips);
    private final Trip trip = mock(Trip.class);

    @BeforeEach
    void setUp() {
        when(trip.getStatus()).thenReturn(TripStatus.IN_PROGRESS);
        when(trips.findByIdForUpdate(1L)).thenReturn(Optional.of(trip));
        when(events.findByEventId("e-1")).thenReturn(Optional.empty());
        when(events.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        AiCallSession session = mock(AiCallSession.class);
        when(session.getTripId()).thenReturn(1L);
        when(sessions.findById(301L)).thenReturn(Optional.of(session));
    }

    private AiDetectionRequest request(Long sessionId, String type) {
        return new AiDetectionRequest("e-1", 1L, sessionId, type, new BigDecimal("0.932149"), "scream-v1",
                Instant.parse("2027-01-02T12:00:00Z"));
    }

    private void assertRejected(AiDetectionRequest request, AiCallErrorCode code) {
        assertThatThrownBy(() -> service.receive(request))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(code));
        verify(events, never()).save(any());
    }

    @Test
    void 감지를_서울_시각으로_저장한다() {
        service.receive(request(301L, "SCREAM"));

        ArgumentCaptor<AiDetectionEvent> saved = ArgumentCaptor.forClass(AiDetectionEvent.class);
        verify(events).save(saved.capture());
        assertThat(saved.getValue().getEventType()).isEqualTo(AiDetectionType.SCREAM);
        assertThat(saved.getValue().getScore()).isEqualTo(new BigDecimal("0.9321"));
        assertThat(saved.getValue().getDetectedAt()).isEqualTo(LocalDateTime.of(2027, 1, 2, 21, 0));
    }

    @Test
    void 같은_eventId는_귀가가_끝난_뒤에도_저장한_결과를_돌려준다() {
        AiDetectionEvent event = mock(AiDetectionEvent.class);
        when(event.getId()).thenReturn(7L);
        when(event.getTripId()).thenReturn(1L);
        when(event.getEventType()).thenReturn(AiDetectionType.SCREAM);
        when(events.findByEventId("e-1")).thenReturn(Optional.of(event));
        when(trip.getStatus()).thenReturn(TripStatus.COMPLETED);

        assertThat(service.receive(request(301L, "SCREAM")).aiDetectionEventId()).isEqualTo(7L);
        verify(events, never()).save(any());
    }

    @Test
    void 다른_감지에_쓴_eventId는_거절한다() {
        AiDetectionEvent event = mock(AiDetectionEvent.class);
        when(event.getTripId()).thenReturn(2L);
        when(events.findByEventId("e-1")).thenReturn(Optional.of(event));

        assertRejected(request(301L, "SCREAM"), AiCallErrorCode.AI_DETECTION_CONFLICT);
    }

    @Test
    void 없는_귀가는_거절한다() {
        when(trips.findByIdForUpdate(1L)).thenReturn(Optional.empty());

        assertRejected(request(301L, "SCREAM"), AiCallErrorCode.TRIP_NOT_FOUND);
    }

    @Test
    void 진행_중이_아닌_귀가는_거절한다() {
        when(trip.getStatus()).thenReturn(TripStatus.COMPLETED);

        assertRejected(request(301L, "SCREAM"), AiCallErrorCode.TRIP_NOT_IN_PROGRESS);
    }

    @Test
    void 다른_귀가의_통화_세션은_거절한다() {
        AiCallSession session = mock(AiCallSession.class);
        when(session.getTripId()).thenReturn(2L);
        when(sessions.findById(301L)).thenReturn(Optional.of(session));

        assertRejected(request(301L, "KEYWORD_DANGER"), AiCallErrorCode.AI_CALL_NOT_FOUND);
    }
}
