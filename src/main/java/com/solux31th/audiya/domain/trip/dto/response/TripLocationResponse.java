package com.solux31th.audiya.domain.trip.dto.response;

// 위치 전송 결과. remainingDistance: 미터, etaSeconds: 초, offRoute: 경로 이탈로 판정된 상태인지
public record TripLocationResponse(
        Integer remainingDistance,
        Integer etaSeconds,
        boolean offRoute
) {
}
