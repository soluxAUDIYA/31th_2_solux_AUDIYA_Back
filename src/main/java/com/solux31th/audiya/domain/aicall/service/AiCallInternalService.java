package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallCompleteRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallContextResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallEndResponse;
import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.exception.AiCallErrorCode;
import com.solux31th.audiya.domain.aicall.port.AiPersonaReader;
import com.solux31th.audiya.domain.aicall.port.SafetySettingReader;
import com.solux31th.audiya.domain.aicall.port.UserCallNameReader;
import com.solux31th.audiya.domain.aicall.repository.AiCallSessionRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

// AI 서버(FastAPI)가 호출하는 처리. 호출자는 내부 키로 확인하므로 사용자 소유권은 보지 않는다
@Service
@RequiredArgsConstructor
public class AiCallInternalService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AiCallSessionRepository aiCallSessionRepository;
    private final AiPersonaReader aiPersonaReader;
    private final SafetySettingReader safetySettingReader;
    private final UserCallNameReader userCallNameReader;
    private final AiCallProperties properties;

    // 통화 설정 조회. 이미 끝난 통화에는 설정을 주지 않는다
    @Transactional(readOnly = true)
    public AiCallContextResponse getContext(Long aiCallSessionId) {
        AiCallSession session = aiCallSessionRepository.findById(aiCallSessionId)
                .orElseThrow(() -> new BusinessException(AiCallErrorCode.AI_CALL_NOT_FOUND));
        if (!session.isConnected()) {
            throw new BusinessException(AiCallErrorCode.AI_CALL_NOT_CONNECTED);
        }
        Integer allowed = session.getMaxDurationSeconds();
        return new AiCallContextResponse(
                session.getId(),
                session.getTripId(),
                userCallNameReader.findFor(session.getUserId()).orElse(null),
                aiPersonaReader.findProfile(session.getUserId(), session.getAiPersonaId()),
                session.getModel(),
                allowed != null ? allowed : properties.maxDurationSeconds(),
                safetySettingReader.findFor(session.getUserId()).orElse(null));
    }

    // 종료 보고. 진행 중이면 종료하고, 앱이 먼저 끝낸 통화면 종료 정보는 두고 사용량만 저장한다
    // 같은 보고가 다시 와도 처음 저장한 사용량을 유지한다. 행을 잠가서 앱의 종료 요청과 겹치지 않게 한다
    @Transactional
    public AiCallEndResponse complete(Long aiCallSessionId, AiCallCompleteRequest request) {
        AiCallSession session = aiCallSessionRepository.findByIdForUpdate(aiCallSessionId)
                .orElseThrow(() -> new BusinessException(AiCallErrorCode.AI_CALL_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(SEOUL);
        session.end(AiCallEndReason.valueOf(request.endReason()), now, properties.maxDurationSeconds());
        session.reportUsage(request.audioInputTokens(), request.audioOutputTokens(),
                request.textInputTokens(), request.textOutputTokens(), now);
        return AiCallEndResponse.from(session);
    }
}
