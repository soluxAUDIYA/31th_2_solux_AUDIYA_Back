package com.solux31th.audiya.domain.trip.tracking;

import java.time.LocalDateTime;

// 귀가 중 위치 판정 상태 (Redis에 귀가별로 보관)
// last*: 마지막으로 판정에 쓴 위치, offRouteCount: 연속 이탈 횟수, anchor*: 정지 판정 기준점
public record TrackingState(
        Double lastLat,
        Double lastLng,
        LocalDateTime lastRecordedAt,
        int offRouteCount,
        boolean offRouteNotified,
        Double anchorLat,
        Double anchorLng,
        LocalDateTime anchorAt,
        boolean stoppedNotified,
        Integer remainingDistance,
        Integer etaSeconds
) {
    public static TrackingState empty() {
        return new TrackingState(null, null, null, 0, false, null, null, null, false, null, null);
    }

    public boolean hasLastLocation() {
        return lastLat != null && lastLng != null && lastRecordedAt != null;
    }

    public boolean hasAnchor() {
        return anchorLat != null && anchorLng != null && anchorAt != null;
    }
}
