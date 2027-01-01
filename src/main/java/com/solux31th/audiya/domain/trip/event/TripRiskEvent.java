package com.solux31th.audiya.domain.trip.event;

import java.math.BigDecimal;
import java.time.Instant;

// 경로 이탈·장시간 정지 감지 결과.
// emergency 도메인 RiskEventRequest(eventId, type, reason, occurredAt)에 그대로 옮길 수 있게 필드를 맞췄다.
// eventId: "{type}:{tripId}:{발생시각 epoch초}" 형식. 같은 이벤트가 두 번 접수되지 않게 하는 키
// 지금은 ApplicationEventPublisher로 발행하고, 위험 이벤트 PR(#59)이 머지되면 RiskEventService 직접 호출로 바꾼다
public record TripRiskEvent(
        Long tripId,
        Long userId,
        TripRiskType type,
        String reason,
        BigDecimal latitude,
        BigDecimal longitude,
        Instant occurredAt,
        String eventId
) {
}
