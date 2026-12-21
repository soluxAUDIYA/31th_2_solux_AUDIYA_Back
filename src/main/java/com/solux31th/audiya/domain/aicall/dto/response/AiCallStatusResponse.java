package com.solux31th.audiya.domain.aicall.dto.response;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

// endReason, endedAt, durationSeconds는 진행 중이면 null. 시각은 오프셋을 포함한다
public record AiCallStatusResponse(
        Long aiCallSessionId,
        Long tripId,
        AiCallStatus status,
        AiCallEndReason endReason,
        OffsetDateTime startedAt,
        OffsetDateTime endedAt,
        Integer durationSeconds
) {
    public static AiCallStatusResponse of(AiCallSession session, ZoneId zone) {
        return new AiCallStatusResponse(session.getId(), session.getTripId(), session.getStatus(),
                session.getEndReason(), toOffset(session.getStartedAt(), zone), toOffset(session.getEndedAt(), zone),
                session.getDurationSeconds());
    }

    private static OffsetDateTime toOffset(LocalDateTime time, ZoneId zone) {
        return time == null ? null : time.atZone(zone).toOffsetDateTime();
    }
}