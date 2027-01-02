package com.solux31th.audiya.domain.aicall.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// AI 위험 감지 이력 (ERD ai_detection_event). 음성, 전사 텍스트, 감지 문구는 저장하지 않는다
// 이력이라 수정하지 않으므로 updated_at은 없다
@Getter
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "ai_detection_event",
        indexes = @Index(name = "idx_ai_detection_event_trip_id_detected_at", columnList = "trip_id, detected_at"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiDetectionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ai_detection_event_id")
    private Long id;

    // AI 서버가 정한 감지 ID. 같은 감지를 다시 보내도 한 번만 저장한다
    @Column(name = "event_id", nullable = false, unique = true, length = 95)
    private String eventId;

    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    // 감지는 AI 통화 중에만 한다
    @Column(name = "ai_call_session_id", nullable = false)
    private Long aiCallSessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private AiDetectionType eventType;

    // 모델 확률(0~1)과 모델 버전. 키워드 감지는 null
    @Column(precision = 5, scale = 4)
    private BigDecimal score;

    @Column(name = "model_version", length = 50)
    private String modelVersion;

    @Column(name = "detected_at", nullable = false)
    private LocalDateTime detectedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Builder
    private AiDetectionEvent(String eventId, Long tripId, Long aiCallSessionId, AiDetectionType eventType,
                             BigDecimal score, String modelVersion, LocalDateTime detectedAt) {
        this.eventId = eventId;
        this.tripId = tripId;
        this.aiCallSessionId = aiCallSessionId;
        this.eventType = eventType;
        this.score = score;
        this.modelVersion = modelVersion;
        this.detectedAt = detectedAt;
    }
}
