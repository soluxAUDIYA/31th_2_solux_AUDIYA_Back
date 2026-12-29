package com.solux31th.audiya.domain.route.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// route.path(JSON 컬럼) 변환. 형식: [[경도, 위도], ...] (GeoJSON 좌표 순서)
public final class PathCodec {

    private PathCodec() {
    }

    public static String encode(List<GeoPoint> path) {
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < path.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            GeoPoint point = path.get(i);
            json.append(String.format(Locale.ROOT, "[%.7f,%.7f]", point.lng(), point.lat()));
        }
        return json.append(']').toString();
    }

    public static List<GeoPoint> decode(String json) {
        List<GeoPoint> path = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return path;
        }
        String[] numbers = json.replaceAll("[\\[\\]\\s]", " ").trim().split("[ ,]+");
        for (int i = 0; i + 1 < numbers.length; i += 2) {
            double lng = Double.parseDouble(numbers[i]);
            double lat = Double.parseDouble(numbers[i + 1]);
            path.add(new GeoPoint(lat, lng));
        }
        return path;
    }

    // 응답용 [[경도, 위도], ...]
    public static List<List<Double>> toCoordinates(List<GeoPoint> path) {
        return path.stream().map(point -> List.of(point.lng(), point.lat())).toList();
    }
}
