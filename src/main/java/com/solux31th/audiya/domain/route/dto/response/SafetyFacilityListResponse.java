package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.entity.FacilityType;

import java.math.BigDecimal;
import java.util.List;

// 지도용 주변 안전시설
// facilities: 중심에서 300m(app.route.map.detail-radius-m) 안의 시설을 하나씩 (가까운 순)
// clusters: 그보다 먼 시설을 격자 칸 단위로 묶은 것 (줌아웃해서 radius를 500m까지 늘렸을 때)
public record SafetyFacilityListResponse(List<FacilityItem> facilities, List<ClusterItem> clusters) {

    // distance: 중심 좌표로부터의 거리(미터)
    public record FacilityItem(
            Long safetyFacilityId,
            FacilityType facilityType,
            BigDecimal latitude,
            BigDecimal longitude,
            int distance
    ) {
    }

    // 묶인 시설들의 평균 좌표와 개수
    public record ClusterItem(
            FacilityType facilityType,
            BigDecimal latitude,
            BigDecimal longitude,
            int count
    ) {
    }
}
