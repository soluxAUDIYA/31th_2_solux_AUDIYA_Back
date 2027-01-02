package com.solux31th.audiya.domain.trip.tracking;

import java.time.LocalDateTime;

// 귀가 중 위치 판정 상태 (Redis에 귀가별로 보관)
// last*: 마지막으로 판정에 쓴 위치, offRouteCount: 연속 이탈 횟수, anchor*: 정지 판정 기준점
// jumpCount: 마지막으로 받아들인 위치 이후 너무 빨라서 거른 위치가 연속 몇 개인지
// anchorPathDistance: 정지 기준점 이후 실제로 움직인 거리(m). GPS 흔들림 크기 이하의 움직임은 세지 않는다
// moveRef*: 마지막으로 이동거리에 반영한 위치. 직전 위치가 아니라 이 위치에서 흔들림 기준보다 멀어졌을 때 거리를 더한다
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
        Integer etaSeconds,
        int jumpCount,
        double anchorPathDistance,
        Double moveRefLat,
        Double moveRefLng
) {
    public static TrackingState empty() {
        return new TrackingState(null, null, null, 0, false, null, null, null, false, null, null, 0, 0, null, null);
    }

    public TrackingState withJumpCount(int count) {
        return new TrackingState(lastLat, lastLng, lastRecordedAt, offRouteCount, offRouteNotified,
                anchorLat, anchorLng, anchorAt, stoppedNotified, remainingDistance, etaSeconds, count, anchorPathDistance,
                moveRefLat, moveRefLng);
    }

    // 위험 전달에 실패했을 때 해당 판정을 '아직 안 보냄'으로 되돌린다. 상황이 이어지면 다음 위치에서 다시 판정된다
    public TrackingState withUndelivered(boolean offRoute, boolean stopped) {
        return new TrackingState(lastLat, lastLng, lastRecordedAt, offRouteCount,
                offRouteNotified && !offRoute, anchorLat, anchorLng, anchorAt, stoppedNotified && !stopped,
                remainingDistance, etaSeconds, jumpCount, anchorPathDistance, moveRefLat, moveRefLng);
    }

    public boolean hasLastLocation() {
        return lastLat != null && lastLng != null && lastRecordedAt != null;
    }

    public boolean hasMoveRef() {
        return moveRefLat != null && moveRefLng != null;
    }

    public boolean hasAnchor() {
        return anchorLat != null && anchorLng != null && anchorAt != null;
    }
}
