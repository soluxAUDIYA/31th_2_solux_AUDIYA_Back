package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WaypointPickerTest {

    // 남북 약 1km 직선 경로
    private final List<GeoPoint> path = List.of(new GeoPoint(37.5400, 126.9648), new GeoPoint(37.5490, 126.9648));

    @Test
    @DisplayName("경로 주변에서 시설이 가장 많이 모인 칸을 경유지로 고르고, 출발지 바로 옆과 경로에서 먼 곳은 뺀다")
    void picksDenseCells() {
        List<SafetyFacility> facilities = new ArrayList<>();
        addCluster(facilities, 37.5445, 126.9660, 6);   // 경로 중간, 약 100m 동쪽 → 1순위
        addCluster(facilities, 37.5425, 126.9636, 4);   // 경로 중간, 약 100m 서쪽 → 2순위
        addCluster(facilities, 37.5401, 126.9650, 9);   // 출발지 바로 옆 → 제외
        addCluster(facilities, 37.5445, 126.9720, 9);   // 경로에서 약 630m → 제외

        List<GeoPoint> waypoints = new WaypointPicker(3, 300, 100).pick(path, facilities);

        assertThat(waypoints).hasSize(2);
        assertThat(GeoUtils.distance(waypoints.get(0), new GeoPoint(37.5445, 126.9660))).isLessThan(30);
    }

    @Test
    @DisplayName("시설이 없으면 경유지도 없다")
    void noFacilities() {
        assertThat(new WaypointPicker(3, 300, 100).pick(path, List.of())).isEmpty();
    }

    private void addCluster(List<SafetyFacility> facilities, double lat, double lng, int count) {
        for (int i = 0; i < count; i++) {
            facilities.add(SafetyFacility.builder()
                    .facilityType(i % 2 == 0 ? FacilityType.CCTV : FacilityType.STREETLIGHT)
                    .latitude(BigDecimal.valueOf(lat + i * 0.00001))
                    .longitude(BigDecimal.valueOf(lng + i * 0.00001))
                    .build());
        }
    }
}
