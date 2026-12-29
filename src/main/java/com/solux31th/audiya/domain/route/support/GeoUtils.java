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

    // 경로를 segmentLength(미터) 구간으로 자른 각 구간 (마지막 구간은 더 짧을 수 있다)
    public static List<Segment> segments(List<GeoPoint> path, double segmentLength) {
        List<Segment> segments = new ArrayList<>();
        double total = length(path);
        if (path.size() < 2 || total == 0) {
            return segments;
        }
        for (double start = 0; start < total; start += segmentLength) {
            double end = Math.min(total, start + segmentLength);
            segments.add(new Segment(pointAlong(path, start), pointAlong(path, (start + end) / 2),
                    pointAlong(path, end), end - start));
        }
        return segments;
    }

    // 경로 시작점에서 distanceAlong(미터) 지점
    public static GeoPoint pointAlong(List<GeoPoint> path, double distanceAlong) {
        double walked = 0;
        for (int i = 1; i < path.size(); i++) {
            GeoPoint from = path.get(i - 1);
            GeoPoint to = path.get(i);
            double segment = distance(from, to);
            if (segment > 0 && walked + segment >= distanceAlong) {
                return interpolate(from, to, Math.max(0, distanceAlong - walked) / segment);
            }
            walked += segment;
        }
        return path.get(path.size() - 1);
    }

    // 점이 다각형(외곽선 좌표 목록) 안에 있는지 (ray casting)
    public static boolean contains(List<GeoPoint> ring, GeoPoint point) {
        boolean inside = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            GeoPoint a = ring.get(i);
            GeoPoint b = ring.get(j);
            if ((a.lat() > point.lat()) != (b.lat() > point.lat())) {
                double crossLng = a.lng() + (point.lat() - a.lat()) * (b.lng() - a.lng()) / (b.lat() - a.lat());
                if (point.lng() < crossLng) {
                    inside = !inside;
                }
            }
        }
        return inside;
    }

    // 선분 p1-p2가 다각형 외곽선과 만나거나 다각형 안에 있는지
    public static boolean intersects(List<GeoPoint> ring, GeoPoint p1, GeoPoint p2) {
        if (contains(ring, p1) || contains(ring, p2)) {
            return true;
        }
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            if (segmentsCross(p1, p2, ring.get(j), ring.get(i))) {
                return true;
            }
        }
        return false;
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

    private static boolean segmentsCross(GeoPoint a, GeoPoint b, GeoPoint c, GeoPoint d) {
        double d1 = cross(c, d, a);
        double d2 = cross(c, d, b);
        double d3 = cross(a, b, c);
        double d4 = cross(a, b, d);
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
    }

    private static double cross(GeoPoint origin, GeoPoint a, GeoPoint b) {
        return (a.lng() - origin.lng()) * (b.lat() - origin.lat()) - (a.lat() - origin.lat()) * (b.lng() - origin.lng());
    }

    private static GeoPoint interpolate(GeoPoint a, GeoPoint b, double t) {
        return new GeoPoint(a.lat() + (b.lat() - a.lat()) * t, a.lng() + (b.lng() - a.lng()) * t);
    }

    // 경로 구간: 시작점, 중심점, 끝점, 길이(미터)
    public record Segment(GeoPoint start, GeoPoint center, GeoPoint end, double length) {
    }

    public record BoundingBox(double minLat, double maxLat, double minLng, double maxLng) {
    }

    // distanceToPath: 경로까지 최단 거리(미터), distanceAlong: 시작점부터 투영점까지 경로 거리(미터)
    public record Projection(double distanceToPath, double distanceAlong) {
    }
}
