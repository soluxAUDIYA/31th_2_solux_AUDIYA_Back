package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.AccidentZone;
import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RouteScorerTest {

    private final RouteScorer scorer = new RouteScorer(25, 20, 50, 1.0, 0.5, 0.5, 1.0, 100, "보행,어린이");

    // 남북으로 약 99m 직선 경로 → 25m 구간 4개 (마지막 구간 약 24m)
    private final List<GeoPoint> path = List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.54739, 126.9648));

    @Test
    @DisplayName("시설이 없으면 0점, 밝은 길 0%")
    void noFacilities() {
        RouteScorer.RouteScore score = scorer.score(path, List.of(), List.of());

        assertThat(score.safetyScore()).isEqualByComparingTo("0");
        assertThat(score.brightRatio()).isEqualByComparingTo("0");
        assertThat(score.cctvCount()).isZero();
        assertThat(score.hasAccidentZone()).isFalse();
    }

    @Test
    @DisplayName("밝은 길은 25m 구간 중심 20m 안 가로등 기준, CCTV는 경로선 50m 안만 센다")
    void brightRatioAndCctv() {
        List<SafetyFacility> facilities = new ArrayList<>();
        // 첫 구간(0~25m) 중심 근처에만 가로등 → 4구간 중 1구간 밝음
        facilities.add(facility(1L, FacilityType.STREETLIGHT, 37.54661, 126.96481));
        // 경로선에서 약 35m 떨어진 CCTV는 포함, 약 70m 떨어진 CCTV는 제외
        facilities.add(facility(2L, FacilityType.CCTV, 37.5470, 126.9652));
        facilities.add(facility(3L, FacilityType.CCTV, 37.5470, 126.9656));

        RouteScorer.RouteScore score = scorer.score(path, facilities, List.of());

        assertThat(score.brightRatio()).isEqualByComparingTo("25");
        assertThat(score.cctvCount()).isEqualTo(1);
        // 100 × (0.5 × 0.25 + 0.5 × 1.0) = 62.5
        assertThat(score.safetyScore()).isEqualByComparingTo("62.5");
    }

    @Test
    @DisplayName("경로가 보행자 사고다발지역 폴리곤을 지나면 겹친 길이만큼 감점된다")
    void accidentPolygon() {
        // 경로 뒤쪽 절반(37.5470 이북)을 덮는 사각형
        String polygon = "{\"type\":\"Polygon\",\"coordinates\":[[[126.9640,37.5470],[126.9656,37.5470],"
                + "[126.9656,37.5480],[126.9640,37.5480],[126.9640,37.5470]]]}";
        List<SafetyFacility> lights = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            lights.add(facility((long) i, FacilityType.STREETLIGHT, 37.54661 + i * 0.000225, 126.96481));
        }

        RouteScorer.RouteScore score = scorer.score(path, lights, List.of(zone("보행자무단횡단", polygon)));

        assertThat(score.hasAccidentZone()).isTrue();
        assertThat(score.accidentOverlapRatio()).isBetween(new BigDecimal("40"), new BigDecimal("80"));
        assertThat(score.safetyScore()).isLessThan(new BigDecimal("50"));
    }

    @Test
    @DisplayName("보행자 관련이 아닌 사고유형은 위험구역에서 뺀다")
    void ignoresNonPedestrianZone() {
        String polygon = "[[[126.9640,37.5460],[126.9656,37.5460],[126.9656,37.5480],[126.9640,37.5480]]]";

        RouteScorer.RouteScore score = scorer.score(path, List.of(), List.of(zone("자전거", polygon)));

        assertThat(score.hasAccidentZone()).isFalse();
    }

    @Test
    @DisplayName("폴리곤이 없으면 중심 100m 안을 지나는지로 판정한다")
    void accidentFallbackCircle() {
        RouteScorer.RouteScore score = scorer.score(path, List.of(), List.of(zone("보행노인", null)));

        assertThat(score.hasAccidentZone()).isTrue();
    }

    private AccidentZone zone(String type, String boundary) {
        return AccidentZone.builder()
                .zoneType(type)
                .centerLat(new BigDecimal("37.5470"))
                .centerLng(new BigDecimal("126.9650"))
                .boundary(boundary)
                .build();
    }

    private SafetyFacility facility(long id, FacilityType type, double lat, double lng) {
        SafetyFacility facility = SafetyFacility.builder()
                .facilityType(type)
                .latitude(BigDecimal.valueOf(lat))
                .longitude(BigDecimal.valueOf(lng))
                .build();
        ReflectionTestUtils.setField(facility, "id", id);
        return facility;
    }
}
