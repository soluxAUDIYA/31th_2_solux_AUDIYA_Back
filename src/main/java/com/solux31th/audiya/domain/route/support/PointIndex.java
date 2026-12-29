package com.solux31th.audiya.domain.route.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

// 반경 검색을 빠르게 하기 위한 격자 색인. 셀 크기는 검색 반경과 같게 두고 주변 9칸만 본다
public final class PointIndex<T> {

    private static final double METERS_PER_DEGREE_LAT = 111_320;

    private final double cellLat;
    private final double cellLng;
    private final Function<T, GeoPoint> locator;
    private final Map<Long, List<T>> cells = new HashMap<>();

    public PointIndex(List<T> items, Function<T, GeoPoint> locator, double cellMeters, double referenceLat) {
        this.locator = locator;
        this.cellLat = cellMeters / METERS_PER_DEGREE_LAT;
        this.cellLng = cellMeters / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(referenceLat)));
        for (T item : items) {
            GeoPoint point = locator.apply(item);
            cells.computeIfAbsent(key(row(point.lat()), col(point.lng())), k -> new ArrayList<>()).add(item);
        }
    }

    // center에서 radius(미터, 셀 크기 이하) 안에 있는 항목
    public List<T> within(GeoPoint center, double radiusMeters) {
        List<T> result = new ArrayList<>();
        long row = row(center.lat());
        long col = col(center.lng());
        for (long r = row - 1; r <= row + 1; r++) {
            for (long c = col - 1; c <= col + 1; c++) {
                List<T> cell = cells.get(key(r, c));
                if (cell == null) {
                    continue;
                }
                for (T item : cell) {
                    if (GeoUtils.distance(center, locator.apply(item)) <= radiusMeters) {
                        result.add(item);
                    }
                }
            }
        }
        return result;
    }

    public boolean anyWithin(GeoPoint center, double radiusMeters) {
        return !within(center, radiusMeters).isEmpty();
    }

    private long row(double lat) {
        return (long) Math.floor(lat / cellLat);
    }

    private long col(double lng) {
        return (long) Math.floor(lng / cellLng);
    }

    private static long key(long row, long col) {
        return row * 10_000_000L + col;
    }
}
