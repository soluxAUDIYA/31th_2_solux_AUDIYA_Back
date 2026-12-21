package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.client.AiServerClient;
import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallEndRequest;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallStartRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallEndResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallStartResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallStatusResponse;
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
import com.solux31th.audiya.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

// AI 통화 세션 시작, 종료, 조회
@Slf4j
@Service
@RequiredArgsConstructor
public class AiCallService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AiCallSessionRepository aiCallSessionRepository;
    private final TripRepository tripRepository;
    private final AiPersonaReader aiPersonaReader;
    private final AiCallTicketProvider ticketProvider;
    private final AiServerClient aiServerClient;
    private final AiCallProperties properties;

    // 통화 시작. 네트워크가 끊긴 뒤 다시 호출하면 재연결로 보고, 이전 세션을 닫고 새 세션을 만든다
    // 한도 초과로 거절해도 이전 세션 정리는 저장되어야 하므로 BusinessException에는 롤백하지 않는다
    @Transactional(noRollbackFor = BusinessException.class)
    public AiCallStartResponse start(Long userId, AiCallStartRequest request) {
        Trip trip = tripRepository.findById(request.tripId())
                .filter(t -> t.getDeletedAt() == null && t.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessException(AiCallErrorCode.TRIP_NOT_FOUND));
        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(AiCallErrorCode.TRIP_NOT_IN_PROGRESS);
        }

        // 이전 세션의 통화 시간도 한도에 들어가도록 한도 확인보다 먼저 정리한다
        endConnectedSessions(trip.getId(), AiCallEndReason.DISCONNECTED);
        checkMonthlyLimit(userId);

        PersonaSnapshot persona = aiPersonaReader.findPersonaFor(userId);
        AiCallSession session = aiCallSessionRepository.save(AiCallSession.builder()
                .userId(userId)
                .tripId(trip.getId())
                .aiPersonaId(persona.aiPersonaId())
                .model(properties.realtimeModel())
                .startedAt(LocalDateTime.now(SEOUL))
                .build());

        return new AiCallStartResponse(
                session.getId(),
                new AiCallStartResponse.Persona(persona.aiPersonaId(), persona.name()),
                properties.wsBaseUrl() + "/ws/ai-calls/" + session.getId(),
                ticketProvider.createTicket(userId, session.getId()),
                ticketProvider.getTtlSeconds(),
                properties.maxDurationSeconds());
    }

    // 통화 종료. 이미 끝난 세션이면 아무것도 바꾸지 않고 성공으로 응답한다 (멱등)
    @Transactional
    public AiCallEndResponse end(Long userId, Long aiCallSessionId, AiCallEndRequest request) {
        AiCallSession session = getOwnedSession(userId, aiCallSessionId);
        if (session.isConnected()) {
            close(session, AiCallEndReason.valueOf(request.reason()));
        }
        return AiCallEndResponse.from(session);
    }

    // 통화 상태 조회
    @Transactional(readOnly = true)
    public AiCallStatusResponse getStatus(Long userId, Long aiCallSessionId) {
        return AiCallStatusResponse.of(getOwnedSession(userId, aiCallSessionId), SEOUL);
    }

    // 귀가의 진행 중인 통화를 모두 종료한다. 없으면 아무것도 하지 않는다
    // 귀가가 끝날 때 trip 도메인이 TRIP_END로 호출한다
    @Transactional
    public void endConnectedSessions(Long tripId, AiCallEndReason reason) {
        aiCallSessionRepository.findByTripIdAndStatus(tripId, AiCallStatus.CONNECTED)
                .forEach(session -> close(session, reason));
    }

    private AiCallSession getOwnedSession(Long userId, Long aiCallSessionId) {
        AiCallSession session = aiCallSessionRepository.findById(aiCallSessionId)
                .orElseThrow(() -> new BusinessException(AiCallErrorCode.AI_CALL_NOT_FOUND));
        if (!session.isOwnedBy(userId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        return session;
    }

    // 이번 달(한국 시간 1일 0시부터) 통화 시간이 한도에 도달했으면 거절한다
    private void checkMonthlyLimit(Long userId) {
        LocalDateTime monthStart = YearMonth.now(SEOUL).atDay(1).atStartOfDay();
        if (aiCallSessionRepository.sumDurationSeconds(userId, monthStart) >= properties.monthlyLimitSeconds()) {
            throw new BusinessException(AiCallErrorCode.AI_CALL_LIMIT_EXCEEDED);
        }
    }

    private void close(AiCallSession session, AiCallEndReason reason) {
        session.end(reason, LocalDateTime.now(SEOUL), properties.maxDurationSeconds());
        requestCloseAfterCommit(session.getId(), reason);
    }

    // AI 서버에 종료를 요청한다. 외부 호출이 DB 트랜잭션을 잡고 있지 않도록 커밋 뒤에 보낸다
    // 실패해도 통화 종료는 성공으로 처리한다
    private void requestCloseAfterCommit(Long aiCallSessionId, AiCallEndReason reason) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    aiServerClient.requestClose(aiCallSessionId, reason);
                } catch (Exception e) {
                    log.warn("AI 서버 종료 요청에 실패했습니다. aiCallSessionId={}", aiCallSessionId, e);
                }
            }
        });
    }
}
