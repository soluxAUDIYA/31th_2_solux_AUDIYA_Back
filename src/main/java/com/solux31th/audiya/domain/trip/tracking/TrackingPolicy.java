package com.solux31th.audiya.domain.trip.tracking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

// 위치 판정 기준값 (application.yaml app.trip.tracking.*, 구현 세부 기준 1번)
// TODO: safety_setting.anomaly_sensitivity(민감도)에 따라 offRouteDistance, stopSeconds를 바꾸는 규칙은 예은님과 정한 뒤 반영한다.
@Component
public class TrackingPolicy {

    private final double offRouteDistance;
    private final int offRouteCount;
    private final double accuracyThreshold;
    private final double maxSpeed;
    private final double stopRadius;
    private final double stopSpeed;
    private final long stopSeconds;
    private final double arrivalRadius;
    private final double walkingSpeed;
    private final long maxFutureSkewSeconds;
    private final int jumpAcceptCount;
    private final double stopJitter;

    public TrackingPolicy(@Value("${app.trip.tracking.off-route-distance-m:50}") double offRouteDistance,
                          @Value("${app.trip.tracking.off-route-count:2}") int offRouteCount,
                          @Value("${app.trip.tracking.accuracy-threshold-m:25}") double accuracyThreshold,
                          @Value("${app.trip.tracking.max-speed-mps:10}") double maxSpeed,
                          @Value("${app.trip.tracking.stop-radius-m:20}") double stopRadius,
                          @Value("${app.trip.tracking.stop-speed-mps:0.5}") double stopSpeed,
                          @Value("${app.trip.tracking.stop-seconds:180}") long stopSeconds,
                          @Value("${app.trip.tracking.arrival-radius-m:50}") double arrivalRadius,
                          @Value("${app.trip.tracking.walking-speed-mps:1.1}") double walkingSpeed,
                          @Value("${app.trip.tracking.max-future-skew-seconds:300}") long maxFutureSkewSeconds,
                          @Value("${app.trip.tracking.jump-accept-count:3}") int jumpAcceptCount,
                          @Value("${app.trip.tracking.stop-jitter-m:4}") double stopJitter) {
        this.offRouteDistance = offRouteDistance;
        this.offRouteCount = offRouteCount;
        this.accuracyThreshold = accuracyThreshold;
        this.maxSpeed = maxSpeed;
        this.stopRadius = stopRadius;
        this.stopSpeed = stopSpeed;
        this.stopSeconds = stopSeconds;
        this.arrivalRadius = arrivalRadius;
        this.walkingSpeed = walkingSpeed;
        this.maxFutureSkewSeconds = maxFutureSkewSeconds;
        this.jumpAcceptCount = jumpAcceptCount;
        this.stopJitter = stopJitter;
    }

    public int jumpAcceptCount() {
        return jumpAcceptCount;
    }

    // 정지 판정에서 이동거리로 세지 않는 한 번의 움직임 크기(m). 이보다 작은 움직임은 GPS 흔들림으로 본다
    public double stopJitter() {
        return stopJitter;
    }

    // 이번 위치에서 정지 판정 이동거리로 셀 최소 움직임(m). 흔들림 크기는 위치 정확도에 따라 달라서
    // 고정값(stop-jitter-m)만 쓰면 정확도가 조금만 나빠도 제자리 흔들림이 이동으로 쌓여 정지를 놓친다.
    // OS가 주는 accuracy는 대략 흔들림 표준편차의 1.5배라서, 연속한 두 위치 사이 흔들림은 대부분 accuracy × 2 안에 들어온다
    public double stopMoveThreshold(Float accuracy) {
        if (accuracy == null) {
            return stopJitter;
        }
        return Math.max(stopJitter, accuracy * 2.0);
    }

    // 기기 시계가 서버보다 허용 오차 이상 빠른 위치인지. 이런 시각이 추적 상태에 저장되면
    // 이후 정상 위치가 전부 "과거 위치"로 보여 판정이 멈추므로 요청 단계에서 거절한다
    public boolean isTooFarInFuture(LocalDateTime recordedAt, LocalDateTime serverNow) {
        return recordedAt.isAfter(serverNow.plusSeconds(maxFutureSkewSeconds));
    }

    // 이번 위치의 이탈 기준 거리. accuracy가 기준(25m)보다 나쁘면 accuracy × 2
    public double offRouteDistance(Float accuracy) {
        if (accuracy != null && accuracy > accuracyThreshold) {
            return accuracy * 2.0;
        }
        return offRouteDistance;
    }

    // 리포트 궤적 계산에서 쓸 수 있는 위치인지 (accuracy가 이탈 기준 거리보다 나쁘면 뺀다)
    public boolean isPreciseEnough(Float accuracy) {
        return accuracy == null || accuracy <= offRouteDistance;
    }

    public int offRouteCount() {
        return offRouteCount;
    }

    public double maxSpeed() {
        return maxSpeed;
    }

    public double stopRadius() {
        return stopRadius;
    }

    public double stopSpeed() {
        return stopSpeed;
    }

    public long stopSeconds() {
        return stopSeconds;
    }

    public double arrivalRadius() {
        return arrivalRadius;
    }

    public double walkingSpeed() {
        return walkingSpeed;
    }
}
