package com.solux31th.audiya.domain.emergency.entity;

import com.solux31th.audiya.domain.emergency.exception.ReleaseErrorCode;
import com.solux31th.audiya.global.entity.BaseTimeEntity;
import com.solux31th.audiya.global.exception.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@Entity
@Table(name = "emergency_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmergencyEvent extends BaseTimeEntity {

    public static final int COUNTDOWN_SECONDS = 10;

    public enum Status { WATCH, ESCALATED, RESOLVED }

    public void releaseByButton(Long expectedVersion, Instant now) {
        if (status != Status.ESCALATED && (status != Status.WATCH || checkInDeadlineAt == null)) {
            throw new BusinessException(ReleaseErrorCode.RELEASE_CONFLICT);
        }
        if (!expectedVersion.equals(version)) {
            throw new BusinessException(ReleaseErrorCode.VERSION_CONFLICT);
        }
        if (status == Status.WATCH && !now.isBefore(checkInDeadlineAt)) {
            throw new BusinessException(ReleaseErrorCode.DEADLINE_PASSED);
        }
        status = Status.RESOLVED;
        resolutionReason = "USER_CANCEL";
        resolvedAt = now;
        checkInDeadlineAt = null;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "emergency_event_id")
    private Long id;

    @Column(nullable = false)
    private Long tripId;

    @Column(nullable = false, length = 30)
    private String triggerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Version
    private Long version;

    @Column(nullable = false)
    private Instant occurredAt;

    private Instant checkInDeadlineAt;
    private Instant escalatedAt;
    private Instant resolvedAt;

    @Column(length = 30)
    private String resolutionReason;

    @Column(length = 500)
    private String recordingObjectKey;

    public static EmergencyEvent watch(Long tripId, String triggerType, Instant occurredAt,
                                       Instant requestedAt, int initialWaitSeconds) {
        EmergencyEvent event = new EmergencyEvent();
        event.tripId = tripId;
        event.triggerType = triggerType;
        event.occurredAt = occurredAt;
        event.status = Status.WATCH;
        event.checkInDeadlineAt = requestedAt.plusSeconds(initialWaitSeconds).plusSeconds(COUNTDOWN_SECONDS);
        return event;
    }

    public Instant countdownStartsAt() {
        return checkInDeadlineAt.minusSeconds(COUNTDOWN_SECONDS);
    }

    public boolean due(Instant now) {
        return status == Status.WATCH && checkInDeadlineAt != null && !now.isBefore(checkInDeadlineAt);
    }

    public void endWithTrip(Instant now) {
        status = Status.RESOLVED;
        resolvedAt = now;
        resolutionReason = "TRIP_END";
        checkInDeadlineAt = null;
    }

    public static EmergencyEvent manualSos(Long tripId, Instant now) {
        EmergencyEvent event = new EmergencyEvent();
        event.tripId = tripId;
        event.triggerType = "MANUAL_SOS";
        event.occurredAt = now;
        event.escalate(now);
        return event;
    }

    public void escalate(Instant now) {
        if (status == Status.RESOLVED) {
            throw new IllegalStateException("종료된 사건입니다.");
        }
        status = Status.ESCALATED;
        checkInDeadlineAt = null;
        escalatedAt = now;
    }
}
