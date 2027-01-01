package com.solux31th.audiya.domain.trip.tracking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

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

    public TrackingPolicy(@Value("${app.trip.tracking.off-route-distance-m:50}") double offRouteDistance,
                          @Value("${app.trip.tracking.off-route-count:2}") int offRouteCount,
                          @Value("${app.trip.tracking.accuracy-threshold-m:25}") double accuracyThreshold,
                          @Value("${app.trip.tracking.max-speed-mps:10}") double maxSpeed,
                          @Value("${app.trip.tracking.stop-radius-m:20}") double stopRadius,
                          @Value("${app.trip.tracking.stop-speed-mps:0.5}") double stopSpeed,
                          @Value("${app.trip.tracking.stop-seconds:180}") long stopSeconds,
                          @Value("${app.trip.tracking.arrival-radius-m:50}") double arrivalRadius,
                          @Value("${app.trip.tracking.walking-speed-mps:1.1}") double walkingSpeed) {
        this.offRouteDistance = offRouteDistance;
        this.offRouteCount = offRouteCount;
        this.accuracyThreshold = accuracyThreshold;
        this.maxSpeed = maxSpeed;
        this.stopRadius = stopRadius;
        this.stopSpeed = stopSpeed;
        this.stopSeconds = stopSeconds;
        this.arrivalRadius = arrivalRadius;
        this.walkingSpeed = walkingSpeed;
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
