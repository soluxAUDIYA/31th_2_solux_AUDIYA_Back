package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.AccidentZone;
import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.support.AccidentZonePolygon;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import com.solux31th.audiya.domain.route.support.PointIndex;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// 경로 안전 점수 계산 (구현 세부 기준 3·4·5번)
// - 밝은 길 비율: 경로를 25m 구간으로 자르고, 구간 중심 20m 안에 가로등이 있는 구간 수 ÷ 전체 구간 수 × 100
// - 경로별 CCTV 수: 경로선(선분)까지 거리가 50m 이하인 CCTV 수
// - 위험구역 겹침: 사고다발지역 폴리곤과 겹치는 구간 길이 ÷ 전체 길이
// - 점수 = 100 × (밝은길비율 × w1 + CCTV밀도 × w2 − 위험구역겹침 × w3), 0~100
// TODO: region_safety_stat 지역 보정 계수는 경로의 행정구역 코드를 구하는 방법이 정해지면 곱한다.
@Component
public class RouteScorer {

    private final double segmentLength;
    private final double lightRadius;
    private final double cctvRadius;
    private final double cctvPer100mFull;
    private final double lightWeight;
    private final double cctvWeight;
    private final double accidentWeight;
    private final double accidentFallbackRadius;
    private final List<String> accidentZoneKeywords;

    public RouteScorer(@Value("${app.route.score.segment-length-m:25}") double segmentLength,
                       @Value("${app.route.score.light-radius-m:20}") double lightRadius,
                       @Value("${app.route.score.cctv-radius-m:50}") double cctvRadius,
                       @Value("${app.route.score.cctv-per-100m-full:1.0}") double cctvPer100mFull,
                       @Value("${app.route.score.light-weight:0.5}") double lightWeight,
                       @Value("${app.route.score.cctv-weight:0.5}") double cctvWeight,
                       @Value("${app.route.score.accident-weight:1.0}") double accidentWeight,
                       @Value("${app.route.score.accident-fallback-radius-m:100}") double accidentFallbackRadius,
                       @Value("${app.route.score.accident-zone-keywords:보행,어린이}") String accidentZoneKeywords) {
        this.segmentLength = segmentLength;
        this.lightRadius = lightRadius;
        this.cctvRadius = cctvRadius;
        this.cctvPer100mFull = cctvPer100mFull;
        this.lightWeight = lightWeight;
        this.cctvWeight = cctvWeight;
        this.accidentWeight = accidentWeight;
        this.accidentFallbackRadius = accidentFallbackRadius;
        this.accidentZoneKeywords = Arrays.stream(accidentZoneKeywords.split(","))
                .map(String::trim)
                .filter(keyword -> !keyword.isEmpty())
                .toList();
    }

    // 시설을 조회할 때 경로 바깥으로 넓힐 거리
    public double facilityMargin() {
        return Math.max(lightRadius, cctvRadius);
    }

    // 사고다발지역은 중심 좌표로 조회하므로 폴리곤 크기만큼 더 넓게 본다
    public double accidentZoneMargin() {
        return Math.max(accidentFallbackRadius, 500);
    }

    public RouteScore score(List<GeoPoint> path, List<SafetyFacility> facilities, List<AccidentZone> accidentZones) {
        List<GeoUtils.Segment> segments = GeoUtils.segments(path, segmentLength);
        double totalLength = GeoUtils.length(path);
        if (segments.isEmpty() || totalLength == 0) {
            return new RouteScore(BigDecimal.ZERO, 0, BigDecimal.ZERO, false, BigDecimal.ZERO);
        }

        // 밝은 길: 구간 중심 20m 안 가로등
        PointIndex<SafetyFacility> lights = new PointIndex<>(
                facilities.stream().filter(f -> f.getFacilityType() == FacilityType.STREETLIGHT).toList(),
                RouteScorer::locate, lightRadius, path.get(0).lat());
        long brightSegments = segments.stream().filter(segment -> lights.anyWithin(segment.center(), lightRadius)).count();
        double brightRatio = (double) brightSegments / segments.size();

        // CCTV: 경로선까지 50m 이하
        int cctvCount = (int) facilities.stream()
                .filter(f -> f.getFacilityType() == FacilityType.CCTV)
                .filter(f -> GeoUtils.project(path, locate(f)).distanceToPath() <= cctvRadius)
                .count();
        double cctvPer100m = cctvCount / (totalLength / 100);
        double cctvDensity = Math.min(1, cctvPer100m / cctvPer100mFull);

        // 위험구역: 사고다발지역과 겹치는 구간 길이 비율
        List<Zone> zones = toZones(accidentZones);
        double overlapLength = 0;
        for (GeoUtils.Segment segment : segments) {
            if (zones.stream().anyMatch(zone -> zone.overlaps(segment))) {
                overlapLength += segment.length();
            }
        }
        double overlapRatio = Math.min(1, overlapLength / totalLength);

        double score = 100 * (lightWeight * brightRatio + cctvWeight * cctvDensity - accidentWeight * overlapRatio);
        score = Math.max(0, Math.min(100, score));

        return new RouteScore(
                BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP),
                cctvCount,
                BigDecimal.valueOf(brightRatio * 100).setScale(2, RoundingMode.HALF_UP),
                overlapRatio > 0,
                BigDecimal.valueOf(overlapRatio * 100).setScale(2, RoundingMode.HALF_UP));
    }

    // 보행자 관련 사고유형만 위험구역으로 쓴다. 폴리곤이 없거나 읽을 수 없으면 중심 반경으로 대신한다
    private List<Zone> toZones(List<AccidentZone> accidentZones) {
        List<Zone> zones = new ArrayList<>();
        for (AccidentZone zone : accidentZones) {
            if (!isTargetType(zone.getZoneType())) {
                continue;
            }
            List<List<GeoPoint>> rings = AccidentZonePolygon.parse(zone.getBoundary());
            GeoPoint center = zone.getCenterLat() == null || zone.getCenterLng() == null
                    ? null
                    : GeoPoint.of(zone.getCenterLat(), zone.getCenterLng());
            if (!rings.isEmpty() || center != null) {
                zones.add(new Zone(rings, center, accidentFallbackRadius));
            }
        }
        return zones;
    }

    private boolean isTargetType(String zoneType) {
        if (accidentZoneKeywords.isEmpty()) {
            return true;
        }
        return zoneType != null && accidentZoneKeywords.stream().anyMatch(zoneType::contains);
    }

    private static GeoPoint locate(SafetyFacility facility) {
        return GeoPoint.of(facility.getLatitude(), facility.getLongitude());
    }

    private record Zone(List<List<GeoPoint>> rings, GeoPoint center, double fallbackRadius) {

        boolean overlaps(GeoUtils.Segment segment) {
            if (!rings.isEmpty()) {
                return rings.stream().anyMatch(ring -> GeoUtils.intersects(ring, segment.start(), segment.end()));
            }
            return GeoUtils.project(List.of(segment.start(), segment.end()), center).distanceToPath() <= fallbackRadius;
        }
    }

    // safetyScore 0~100, brightRatio 0~100(%), accidentOverlapRatio 0~100(%, 저장하지 않고 비교·로그용)
    public record RouteScore(BigDecimal safetyScore, int cctvCount, BigDecimal brightRatio, boolean hasAccidentZone,
                             BigDecimal accidentOverlapRatio) {
    }
}
