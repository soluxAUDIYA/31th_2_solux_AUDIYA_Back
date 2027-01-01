package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.client.AiServerClient;
import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallEndRequest;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallStartRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallStartResponse;
import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;
import com.solux31th.audiya.domain.aicall.exception.AiCallErrorCode;
import com.solux31th.audiya.domain.aicall.port.AiPersonaReader;
import com.solux31th.audiya.domain.aicall.port.PersonaSnapshot;
import com.solux31th.audiya.domain.aicall.repository.AiCallSessionRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiCallServiceTest {

    // 서비스와 같은 시간대를 써야 실행하는 PC의 시간대와 관계없이 통화 시간이 맞는다
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private static final Long USER_ID = 1L;
    private static final Long TRIP_ID = 10L;
    private static final int MAX_DURATION = 300;
    private static final long MONTHLY_LIMIT = 1800;

    private final AiCallSessionRepository sessionRepository = mock(AiCallSessionRepository.class);
    private final TripRepository tripRepository = mock(TripRepository.class);
    private final AiPersonaReader personaReader = mock(AiPersonaReader.class);
    private final AiCallTicketProvider ticketProvider = mock(AiCallTicketProvider.class);
    private final AiServerClient aiServerClient = mock(AiServerClient.class);
    private final AiCallProperties properties = new AiCallProperties("ws://ai", "unused", 60,
            MAX_DURATION, MONTHLY_LIMIT, "gpt-realtime", 1L);

    private AiCallService service;

    @BeforeEach
    void setUp() {
        // close()가 커밋 뒤 작업을 등록하므로 트랜잭션 동기화를 켜 둔다
        TransactionSynchronizationManager.initSynchronization();
        service = new AiCallService(sessionRepository, tripRepository, personaReader, ticketProvider,
                aiServerClient, properties);
        when(personaReader.findPersonaFor(USER_ID)).thenReturn(new PersonaSnapshot(1L, "기본 페르소나"));
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            AiCallSession saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 100L);
            return saved;
        });
        when(ticketProvider.createTicket(anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyInt())).thenReturn("ticket");
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void 통화_시작은_귀가_행을_잠근_뒤_처리한다() {
        givenTrip(TripStatus.IN_PROGRESS);

        service.start(USER_ID, new AiCallStartRequest(TRIP_ID));

        verify(tripRepository).findByIdForUpdate(TRIP_ID);
        verify(tripRepository, never()).findById(anyLong());
    }

    @Test
    void 이번_달_남은_시간이_1회_최대보다_적으면_남은_시간만큼만_허용한다() {
        givenTrip(TripStatus.IN_PROGRESS);
        when(sessionRepository.sumDurationSeconds(eq(USER_ID), any())).thenReturn(MONTHLY_LIMIT - 40);

        AiCallStartResponse response = service.start(USER_ID, new AiCallStartRequest(TRIP_ID));

        assertThat(response.maxDurationSeconds()).isEqualTo(40);
        verify(ticketProvider).createTicket(USER_ID, 100L, 40);
    }

    @Test
    void 남은_시간이_충분하면_1회_최대_시간을_허용한다() {
        givenTrip(TripStatus.IN_PROGRESS);
        when(sessionRepository.sumDurationSeconds(eq(USER_ID), any())).thenReturn(0L);

        assertThat(service.start(USER_ID, new AiCallStartRequest(TRIP_ID)).maxDurationSeconds())
                .isEqualTo(MAX_DURATION);
    }

    @Test
    void 시작할_때_허용한_시간을_세션에_저장한다() {
        givenTrip(TripStatus.IN_PROGRESS);
        when(sessionRepository.sumDurationSeconds(eq(USER_ID), any())).thenReturn(MONTHLY_LIMIT - 40);
        ArgumentCaptor<AiCallSession> saved = ArgumentCaptor.forClass(AiCallSession.class);

        service.start(USER_ID, new AiCallStartRequest(TRIP_ID));

        verify(sessionRepository).save(saved.capture());
        assertThat(saved.getValue().getMaxDurationSeconds()).isEqualTo(40);
    }

    @Test
    void 종료가_늦어도_통화_시간은_세션에_허용한_시간까지만_기록한다() {
        AiCallSession session = AiCallSession.builder().userId(USER_ID).tripId(TRIP_ID).aiPersonaId(1L)
                .model("gpt-realtime").startedAt(LocalDateTime.now(SEOUL).minusSeconds(120)).maxDurationSeconds(40).build();
        ReflectionTestUtils.setField(session, "id", 100L);
        when(sessionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(session));

        service.end(USER_ID, 100L, new AiCallEndRequest("USER_END"));

        assertThat(session.getDurationSeconds()).isEqualTo(40);
    }

    @Test
    void 재연결로_정리할_때도_세션에_허용한_시간까지만_기록한다() {
        AiCallSession session = AiCallSession.builder().userId(USER_ID).tripId(TRIP_ID).aiPersonaId(1L)
                .model("gpt-realtime").startedAt(LocalDateTime.now(SEOUL).minusSeconds(120)).maxDurationSeconds(40).build();
        when(sessionRepository.findByTripIdAndStatus(TRIP_ID, AiCallStatus.CONNECTED)).thenReturn(List.of(session));

        service.endConnectedSessions(TRIP_ID, AiCallEndReason.DISCONNECTED);

        assertThat(session.getDurationSeconds()).isEqualTo(40);
    }

    @Test
    void 허용_시간이_없는_이전_세션은_1회_최대_시간까지만_기록한다() {
        AiCallSession session = AiCallSession.builder().userId(USER_ID).tripId(TRIP_ID).aiPersonaId(1L)
                .model("gpt-realtime").startedAt(LocalDateTime.now(SEOUL).minusSeconds(1000)).build();

        session.end(AiCallEndReason.DISCONNECTED, LocalDateTime.now(SEOUL), MAX_DURATION);

        assertThat(session.getDurationSeconds()).isEqualTo(MAX_DURATION);
    }

    @Test
    void 허용_시간이_음수로_저장된_세션도_0초로_종료한다() {
        AiCallSession session = AiCallSession.builder().userId(USER_ID).tripId(TRIP_ID).aiPersonaId(1L)
                .model("gpt-realtime").startedAt(LocalDateTime.now().minusSeconds(30)).maxDurationSeconds(-1).build();

        session.end(AiCallEndReason.DISCONNECTED, LocalDateTime.now(), MAX_DURATION);

        assertThat(session.getStatus()).isEqualTo(AiCallStatus.ENDED);
        assertThat(session.getDurationSeconds()).isZero();
    }

    @Test
    void 남은_시간이_없으면_AI_CALL_LIMIT_EXCEEDED() {
        givenTrip(TripStatus.IN_PROGRESS);
        when(sessionRepository.sumDurationSeconds(eq(USER_ID), any())).thenReturn(MONTHLY_LIMIT);

        assertThatThrownBy(() -> service.start(USER_ID, new AiCallStartRequest(TRIP_ID)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AiCallErrorCode.AI_CALL_LIMIT_EXCEEDED);
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void 종료는_세션_행을_잠근_뒤_처리한다() {
        AiCallSession session = connectedSession();
        when(sessionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(session));

        service.end(USER_ID, 100L, new AiCallEndRequest("USER_END"));

        verify(sessionRepository, never()).findById(anyLong());
        assertThat(session.getStatus()).isEqualTo(AiCallStatus.ENDED);
        assertThat(session.getEndReason()).isEqualTo(AiCallEndReason.USER_END);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
    }

    @Test
    void 이미_끝난_세션은_처음_기록한_종료_정보를_유지하고_AI_서버에_다시_요청하지_않는다() {
        AiCallSession session = connectedSession();
        session.end(AiCallEndReason.USER_END, LocalDateTime.now(SEOUL).minusSeconds(5), MAX_DURATION);
        LocalDateTime firstEndedAt = session.getEndedAt();
        Integer firstDuration = session.getDurationSeconds();
        when(sessionRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(session));

        service.end(USER_ID, 100L, new AiCallEndRequest("DISCONNECTED"));

        assertThat(session.getEndReason()).isEqualTo(AiCallEndReason.USER_END);
        assertThat(session.getEndedAt()).isEqualTo(firstEndedAt);
        assertThat(session.getDurationSeconds()).isEqualTo(firstDuration);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void 귀가의_진행_중인_세션은_잠금_조회로_종료한다() {
        AiCallSession session = connectedSession();
        when(sessionRepository.findByTripIdAndStatus(TRIP_ID, AiCallStatus.CONNECTED)).thenReturn(List.of(session));

        service.endConnectedSessions(TRIP_ID, AiCallEndReason.TRIP_END);

        assertThat(session.getEndReason()).isEqualTo(AiCallEndReason.TRIP_END);
    }

    private void givenTrip(TripStatus status) {
        Trip trip = Trip.builder().userId(USER_ID).build();
        ReflectionTestUtils.setField(trip, "id", TRIP_ID);
        ReflectionTestUtils.setField(trip, "status", status);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(trip));
    }

    private AiCallSession connectedSession() {
        AiCallSession session = AiCallSession.builder().userId(USER_ID).tripId(TRIP_ID).aiPersonaId(1L)
                .model("gpt-realtime").startedAt(LocalDateTime.now(SEOUL).minusSeconds(30)).build();
        ReflectionTestUtils.setField(session, "id", 100L);
        return session;
    }
}
