package com.solux31th.audiya.domain.route.support;

import java.util.ArrayList;
import java.util.List;

// 거리·경로 계산. 귀가 경로는 수 km 이내라 구간 계산은 평면 근사(equirectangular)를 쓴다.
public final class GeoUtils {

    private static final double EARTH_RADIUS_M = 6_371_000;
    private static final double METERS_PER_DEGREE_LAT = 111_320;

    private GeoUtils() {
    }

    // 두 좌표 사이 거리 (미터, haversine)
    public static double distance(GeoPoint a, GeoPoint b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat()))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    // 중심에서 radius(미터)를 덮는 위경도 사각형. DB에서 후보를 좁힐 때 쓴다
    public static BoundingBox boundingBox(GeoPoint center, double radiusMeters) {
        double dLat = radiusMeters / METERS_PER_DEGREE_LAT;
        double dLng = radiusMeters / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(center.lat())));
        return new BoundingBox(center.lat() - dLat, center.lat() + dLat, center.lng() - dLng, center.lng() + dLng);
    }

    // 경로 전체를 덮고 margin(미터)만큼 넓힌 사각형
    public static BoundingBox boundingBox(List<GeoPoint> path, double marginMeters) {
        double minLat = Double.MAX_VALUE;
        double maxLat = -Double.MAX_VALUE;
        double minLng = Double.MAX_VALUE;
        double maxLng = -Double.MAX_VALUE;
        for (GeoPoint p : path) {
            minLat = Math.min(minLat, p.lat());
            maxLat = Math.max(maxLat, p.lat());
            minLng = Math.min(minLng, p.lng());
            maxLng = Math.max(maxLng, p.lng());
        }
        double dLat = marginMeters / METERS_PER_DEGREE_LAT;
        double dLng = marginMeters / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians((minLat + maxLat) / 2)));
        return new BoundingBox(minLat - dLat, maxLat + dLat, minLng - dLng, maxLng + dLng);
    }

    // 경로 총 길이 (미터)
    public static double length(List<GeoPoint> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += distance(path.get(i - 1), path.get(i));
        }
        return total;
    }

    // 경로를 따라 interval(미터)마다 점을 찍는다. 시작점과 끝점을 포함한다
    public static List<GeoPoint> sample(List<GeoPoint> path, double intervalMeters) {
        List<GeoPoint> samples = new ArrayList<>();
        if (path.isEmpty()) {
            return samples;
        }
        samples.add(path.get(0));
        double carried = 0;
        for (int i = 1; i < path.size(); i++) {
            GeoPoint from = path.get(i - 1);
            GeoPoint to = path.get(i);
            double segment = distance(from, to);
            if (segment == 0) {
                continue;
            }
            double position = intervalMeters - carried;
            while (position <= segment) {
                samples.add(interpolate(from, to, position / segment));
                position += intervalMeters;
            }
            carried = segment - (position - intervalMeters);
        }
        GeoPoint last = path.get(path.size() - 1);
        if (!samples.get(samples.size() - 1).equals(last)) {
            samples.add(last);
        }
        return samples;
    }

    // 점을 경로에 투영한 결과: 경로까지 거리, 투영점까지의 경로상 거리
    public static Projection project(List<GeoPoint> path, GeoPoint point) {
        if (path.size() == 1) {
            return new Projection(distance(path.get(0), point), 0);
        }
        double best = Double.MAX_VALUE;
        double bestAlong = 0;
        double along = 0;
        for (int i = 1; i < path.size(); i++) {
            GeoPoint a = path.get(i - 1);
            GeoPoint b = path.get(i);
            double segment = distance(a, b);
            double t = segmentRatio(a, b, point);
            GeoPoint nearest = interpolate(a, b, t);
            double d = distance(nearest, point);
            if (d < best) {
                best = d;
                bestAlong = along + segment * t;
            }
            along += segment;
        }
        return new Projection(best, bestAlong);
    }

    // a→b 선분 위에서 point와 가장 가까운 위치 (0~1)
    private static double segmentRatio(GeoPoint a, GeoPoint b, GeoPoint point) {
        double cosLat = Math.cos(Math.toRadians((a.lat() + b.lat()) / 2));
        double bx = (b.lng() - a.lng()) * cosLat;
        double by = b.lat() - a.lat();
        double px = (point.lng() - a.lng()) * cosLat;
        double py = point.lat() - a.lat();
        double lengthSquared = bx * bx + by * by;
        if (lengthSquared == 0) {
            return 0;
        }
        return Math.max(0, Math.min(1, (px * bx + py * by) / lengthSquared));
    }

    private static GeoPoint interpolate(GeoPoint a, GeoPoint b, double t) {
        return new GeoPoint(a.lat() + (b.lat() - a.lat()) * t, a.lng() + (b.lng() - a.lng()) * t);
    }

    public record BoundingBox(double minLat, double maxLat, double minLng, double maxLng) {
    }

    // distanceToPath: 경로까지 최단 거리(미터), distanceAlong: 시작점부터 투영점까지 경로 거리(미터)
    public record Projection(double distanceToPath, double distanceAlong) {
    }
}
