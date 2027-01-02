package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallCompleteRequest;
import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;
import com.solux31th.audiya.domain.aicall.exception.AiCallErrorCode;
import com.solux31th.audiya.domain.aicall.port.AiPersonaReader;
import com.solux31th.audiya.domain.aicall.port.PersonaProfile;
import com.solux31th.audiya.domain.aicall.port.SafetySettingReader;
import com.solux31th.audiya.domain.aicall.port.UserCallNameReader;
import com.solux31th.audiya.domain.aicall.repository.AiCallSessionRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiCallInternalServiceTest {

    // 서비스와 같은 시간대를 써야 실행하는 PC의 시간대와 관계없이 통화 시간이 맞는다
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AiCallSessionRepository repository = mock(AiCallSessionRepository.class);
    private final AiPersonaReader personaReader = mock(AiPersonaReader.class);
    private final UserCallNameReader userCallNameReader = mock(UserCallNameReader.class);
    private final AiCallProperties properties = new AiCallProperties(
            "ws://localhost:8000", "secret", 60, 300, 1800, "gpt-realtime", 1L);
    private final AiCallInternalService service =
            new AiCallInternalService(repository, personaReader, mock(SafetySettingReader.class), userCallNameReader, properties);

    private AiCallSession session;

    @BeforeEach
    void setUp() {
        session = AiCallSession.builder()
                .userId(1L).tripId(2L).aiPersonaId(3L).model("gpt-realtime")
                .startedAt(LocalDateTime.now(SEOUL).minusSeconds(30))
                .maxDurationSeconds(120)
                .build();
        ReflectionTestUtils.setField(session, "id", 10L);
        when(repository.findById(10L)).thenReturn(Optional.of(session));
        when(repository.findByIdForUpdate(10L)).thenReturn(Optional.of(session));
        when(personaReader.findProfile(1L, 3L)).thenReturn(new PersonaProfile(3L, "민지", "프롬프트", null));
        when(userCallNameReader.findFor(1L)).thenReturn(Optional.of("다은"));
    }

    private AiCallCompleteRequest report(String reason, long tokens) {
        return new AiCallCompleteRequest(reason, tokens, tokens, tokens, tokens);
    }

    @Test
    void 진행_중인_통화의_설정을_조회한다() {
        var context = service.getContext(10L);

        assertThat(context.tripId()).isEqualTo(2L);
        assertThat(context.userName()).isEqualTo("다은");
        assertThat(context.persona().name()).isEqualTo("민지");
        assertThat(context.maxDurationSeconds()).isEqualTo(120);
        assertThat(context.safety()).isNull();
    }

    @Test
    void 종료된_통화의_설정은_주지_않는다() {
        session.end(AiCallEndReason.USER_END, LocalDateTime.now(SEOUL), 300);

        assertThatThrownBy(() -> service.getContext(10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AiCallErrorCode.AI_CALL_NOT_CONNECTED));
    }

    @Test
    void 없는_통화는_404다() {
        assertThatThrownBy(() -> service.complete(99L, report("USER_END", 1)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AiCallErrorCode.AI_CALL_NOT_FOUND));
    }

    @Test
    void 진행_중인_통화는_종료하고_사용량을_저장한다() {
        var response = service.complete(10L, report("TIME_LIMIT", 100));

        assertThat(response.status()).isEqualTo(AiCallStatus.ENDED);
        assertThat(session.getEndReason()).isEqualTo(AiCallEndReason.TIME_LIMIT);
        assertThat(session.getAudioInputTokens()).isEqualTo(100);
    }

    @Test
    void 오류_종료는_FAILED다() {
        service.complete(10L, report("ERROR", 0));

        assertThat(session.getStatus()).isEqualTo(AiCallStatus.FAILED);
    }

    @Test
    void 앱이_먼저_끝낸_통화는_종료_정보를_두고_사용량만_저장한다() {
        session.end(AiCallEndReason.USER_END, LocalDateTime.now(SEOUL), 300);
        LocalDateTime endedAt = session.getEndedAt();

        service.complete(10L, report("DISCONNECTED", 50));

        assertThat(session.getEndReason()).isEqualTo(AiCallEndReason.USER_END);
        assertThat(session.getEndedAt()).isEqualTo(endedAt);
        assertThat(session.getTextOutputTokens()).isEqualTo(50);
    }

    @Test
    void 같은_보고가_다시_오면_처음_사용량을_유지한다() {
        service.complete(10L, report("USER_END", 0));
        service.complete(10L, report("USER_END", 999));

        assertThat(session.getAudioOutputTokens()).isZero();
    }
}
