package com.solux31th.audiya.domain.aicall.entity;

import com.solux31th.audiya.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

// AI 통화 세션 (ERD ai_call_session). user, trip, ai_persona는 다른 도메인이므로 ID만 보관한다
// 재연결하면 새 세션을 만들기 때문에 귀가 하나에 세션이 여러 개일 수 있다
@Getter
@Entity
@Table(
        name = "ai_call_session",
        indexes = {
                @Index(name = "idx_ai_call_session_user_id_started_at", columnList = "user_id, started_at"),
                @Index(name = "idx_ai_call_session_trip_id_status", columnList = "trip_id, status")
        }
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiCallSession extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ai_call_session_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    @Column(name = "ai_persona_id", nullable = false)
    private Long aiPersonaId;

    // 사용한 Realtime 모델명
    @Column(nullable = false, length = 50)
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiCallStatus status;

    // 진행 중이면 null
    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 30)
    private AiCallEndReason endReason;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    // 이번 통화에 허용한 시간(초). 시작할 때 1회 최대 시간과 이번 달 남은 시간 중 작은 값으로 정한다
    // 이 컬럼이 생기기 전에 만든 세션은 null이고, 종료할 때 1회 최대 시간을 대신 쓴다
    @Column(name = "max_duration_seconds")
    private Integer maxDurationSeconds;

    // 토큰 사용량은 AI 서버의 종료 보고를 받을 때 채운다. 비용 계산은 후속 이슈
    @Column(name = "audio_input_tokens", nullable = false)
    private long audioInputTokens;

    @Column(name = "audio_output_tokens", nullable = false)
    private long audioOutputTokens;

    @Column(name = "text_input_tokens", nullable = false)
    private long textInputTokens;

    @Column(name = "text_output_tokens", nullable = false)
    private long textOutputTokens;

    @Column(name = "estimated_cost", precision = 10, scale = 4)
    private BigDecimal estimatedCost;

    // 사용량 보고를 받은 시각. 아직 받지 않았으면 null
    @Column(name = "usage_reported_at")
    private LocalDateTime usageReportedAt;

    @Builder
    private AiCallSession(Long userId, Long tripId, Long aiPersonaId, String model, LocalDateTime startedAt,
                          Integer maxDurationSeconds) {
        this.userId = userId;
        this.maxDurationSeconds = maxDurationSeconds;
        this.tripId = tripId;
        this.aiPersonaId = aiPersonaId;
        this.model = model;
        this.startedAt = startedAt;
        this.status = AiCallStatus.CONNECTED;
    }

    public boolean isConnected() {
        return status == AiCallStatus.CONNECTED;
    }

    public boolean isOwnedBy(Long userId) {
        return this.userId.equals(userId);
    }

    // 통화 종료. 앱이 꺼져 늦게 정리된 세션이 월 한도를 넘겨 쓰지 않도록, 통화 시간은 이 세션에 허용한 시간까지만 기록한다
    // 허용 시간이 없는 이전 세션은 defaultMaxDurationSeconds(1회 최대 시간)까지만 기록한다
    // 이미 끝난 세션이면 처음 기록한 종료 정보를 유지하고 false를 돌려준다
    public boolean end(AiCallEndReason reason, LocalDateTime now, int defaultMaxDurationSeconds) {
        if (!isConnected()) {
            return false;
        }
        long elapsed = Duration.between(startedAt, now).toSeconds();
        this.status = reason == AiCallEndReason.ERROR ? AiCallStatus.FAILED : AiCallStatus.ENDED;
        this.endReason = reason;
        this.endedAt = now;
        int limit = maxDurationSeconds != null ? maxDurationSeconds : defaultMaxDurationSeconds;
        // 음수 허용 시간이 저장돼 있어도 종료는 실패하지 않아야 한다
        this.durationSeconds = (int) Math.clamp(elapsed, 0L, (long) Math.max(limit, 0));
        return true;
    }

    // AI 서버가 보고한 토큰 사용량을 저장한다. 이미 저장했으면 처음 값을 유지한다
    public void reportUsage(long audioInput, long audioOutput, long textInput, long textOutput, LocalDateTime now) {
        if (usageReportedAt != null) {
            return;
        }
        this.audioInputTokens = audioInput;
        this.audioOutputTokens = audioOutput;
        this.textInputTokens = textInput;
        this.textOutputTokens = textOutput;
        this.usageReportedAt = now;
    }
}
