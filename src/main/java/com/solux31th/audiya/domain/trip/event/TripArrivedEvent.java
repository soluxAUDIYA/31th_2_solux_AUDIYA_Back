package com.solux31th.audiya.domain.trip.event;

import java.time.LocalDateTime;

// 안심 귀가 완료(도착) 이벤트. emergency 도메인에서 받아 보호자에게 도착 문자를 보낸다.
// 문자를 보낸 뒤 TripQueryService.markArrivalNotified(tripId)로 발송 여부를 남긴다.
public record TripArrivedEvent(
        Long tripId,
        Long userId,
        Long tripReportId,
        LocalDateTime arrivedAt
) {
}
