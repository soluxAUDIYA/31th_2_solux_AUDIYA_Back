package com.solux31th.audiya.domain.emergency.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

@Getter
@Entity
@Table(name = "emergency_event_log")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmergencyEventLog {

    public static EmergencyEventLog release(EmergencyEvent event, EmergencyEvent.Status previous, String requestKey, String detail) {
        EmergencyEventLog log = new EmergencyEventLog();
        log.emergencyEventId = event.getId();
        log.eventType = "SAFE_RESPONSE";
        log.previousStatus = previous.name();
        log.newStatus = event.getStatus();
        log.sourceEventKey = requestKey;
        log.occurredAt = event.getResolvedAt();
        log.detail = detail;
        return log;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "emergency_event_log_id")
    private Long id;

    @Column(nullable = false)
    private Long emergencyEventId;

    @Column(nullable = false, length = 30)
    private String eventType;

    @Column(length = 20)
    private String previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmergencyEvent.Status newStatus;

    @Column(nullable = false, unique = true, length = 100)
    private String sourceEventKey;

    @JdbcTypeCode(SqlTypes.JSON)
    private String detail;

    @Column(nullable = false)
    private Instant occurredAt;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Long aiDetectionEventId;

    public static EmergencyEventLog record(Long eventId, String type, String previousStatus,
                                           String key, Instant now, String detail) {
        return record(eventId, type, previousStatus, EmergencyEvent.Status.ESCALATED, key, now, detail);
    }

    public static EmergencyEventLog record(Long eventId, String type, String previousStatus,
                                           EmergencyEvent.Status status, String key, Instant now, String detail) {
        EmergencyEventLog log = new EmergencyEventLog();
        log.emergencyEventId = eventId;
        log.eventType = type;
        log.previousStatus = previousStatus;
        log.newStatus = status;
        log.sourceEventKey = key;
        log.occurredAt = now;
        log.detail = detail;
        return log;
    }
}
