package com.solux31th.audiya.domain.trip.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// 귀가 진행 현황. 아직 위치를 받지 못했으면 current*, lastRecordedAt은 null이고 남은 거리는 경로 전체 거리
public record TripProgressResponse(
        Long tripId,
        BigDecimal currentLat,
        BigDecimal currentLng,
        LocalDateTime lastRecordedAt,
        Integer remainingDistance,
        Integer etaSeconds,
        long elapsedSeconds,
        boolean offRoute
) {
}
