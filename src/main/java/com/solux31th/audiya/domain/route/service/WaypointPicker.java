package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 안심 경로 후보의 경유지 고르기 (구현 세부 기준 5번 "후보 생성")
// 최단 경로 주변을 격자로 나눠 CCTV·가로등이 가장 많이 모인 칸의 중심을 경유지로 고른다.
// - 최단 경로에서 waypoint-search-radius(300m) 안, 경로의 앞뒤 10%는 제외 (출발·도착 바로 옆은 의미가 없다)
// - 고른 경유지끼리는 칸 크기의 2배 이상 떨어지게 한다
@Component
public class WaypointPicker {

    private static final double METERS_PER_DEGREE_LAT = 111_320;
    private static final int MIN_FACILITIES_PER_CELL = 3;

    private final int maxCandidates;
    private final double searchRadius;
    private final double cellSize;

    public WaypointPicker(@Value("${app.route.max-waypoint-candidates:3}") int maxCandidates,
                          @Value("${app.route.waypoint-search-radius-m:300}") double searchRadius,
                          @Value("${app.route.waypoint-cell-m:100}") double cellSize) {
        this.maxCandidates = maxCandidates;
        this.searchRadius = searchRadius;
        this.cellSize = cellSize;
    }

    public double searchRadius() {
        return searchRadius;
    }

    public List<GeoPoint> pick(List<GeoPoint> shortestPath, List<SafetyFacility> facilities) {
        if (shortestPath.size() < 2 || facilities.isEmpty()) {
            return List.of();
        }
        double routeLength = GeoUtils.length(shortestPath);
        double referenceLat = shortestPath.get(0).lat();
        double cellLat = cellSize / METERS_PER_DEGREE_LAT;
        double cellLng = cellSize / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(referenceLat)));

        // 칸별 시설 수와 좌표 합
        Map<Long, double[]> cells = new HashMap<>();
        for (SafetyFacility facility : facilities) {
            double lat = facility.getLatitude().doubleValue();
            double lng = facility.getLongitude().doubleValue();
            long key = (long) Math.floor(lat / cellLat) * 10_000_000L + (long) Math.floor(lng / cellLng);
            double[] cell = cells.computeIfAbsent(key, k -> new double[3]);
            cell[0]++;
            cell[1] += lat;
            cell[2] += lng;
        }

        List<Cell> candidates = new ArrayList<>();
        for (double[] cell : cells.values()) {
            if (cell[0] < MIN_FACILITIES_PER_CELL) {
                continue;
            }
            GeoPoint center = new GeoPoint(cell[1] / cell[0], cell[2] / cell[0]);
            GeoUtils.Projection projection = GeoUtils.project(shortestPath, center);
            boolean nearRoute = projection.distanceToPath() <= searchRadius;
            boolean middleOfRoute = projection.distanceAlong() >= routeLength * 0.1
                    && projection.distanceAlong() <= routeLength * 0.9;
            if (nearRoute && middleOfRoute) {
                candidates.add(new Cell(center, (int) cell[0]));
            }
        }
        candidates.sort(Comparator.comparingInt(Cell::count).reversed());

        List<GeoPoint> picked = new ArrayList<>();
        for (Cell candidate : candidates) {
            boolean farFromOthers = picked.stream()
                    .allMatch(point -> GeoUtils.distance(point, candidate.center()) >= cellSize * 2);
            if (farFromOthers) {
                picked.add(candidate.center());
            }
            if (picked.size() >= maxCandidates) {
                break;
            }
        }
        return picked;
    }

    private record Cell(GeoPoint center, int count) {
    }
}
