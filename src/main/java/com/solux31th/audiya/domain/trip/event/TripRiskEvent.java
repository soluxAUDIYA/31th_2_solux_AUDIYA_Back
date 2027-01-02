package com.solux31th.audiya.domain.trip.event;

import java.math.BigDecimal;
import java.time.Instant;

// 경로 이탈·장시간 정지 감지 결과.
// emergency 도메인 RiskEventRequest(eventId, type, reason, occurredAt)에 그대로 옮길 수 있게 필드를 맞췄다.
// eventId: "{type}:{tripId}:{발생시각 epoch초}" 형식. 같은 이벤트가 두 번 접수되지 않게 하는 키
// 위치 저장 트랜잭션이 끝난 뒤 TripRiskReporter가 RiskEventService.receive로 전달한다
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
