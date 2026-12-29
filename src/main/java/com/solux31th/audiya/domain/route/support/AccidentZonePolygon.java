package com.solux31th.audiya.domain.route.support;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// 사고다발지역 폴리곤 문자열을 외곽선 좌표 목록으로 읽는다.
// GeoJSON(Polygon/MultiPolygon, [경도, 위도]) 형식과 WKT(POLYGON((경도 위도, ...))) 형식을 모두 받는다.
// 국내 좌표만 다루므로 두 값 중 큰 값을 경도, 작은 값을 위도로 본다.
// 위경도가 아닌 좌표(투영 좌표 등)이거나 읽을 수 없으면 빈 목록을 돌려준다.
public final class AccidentZonePolygon {

    private static final Pattern JSON_PAIR = Pattern.compile("\\[\\s*(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)\\s*]");
    private static final Pattern WKT_PAIR = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s+(-?\\d+(?:\\.\\d+)?)");

    private AccidentZonePolygon() {
    }

    public static List<List<GeoPoint>> parse(String text) {
        List<List<GeoPoint>> rings = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return rings;
        }
        boolean wkt = text.trim().toUpperCase().startsWith("POLYGON") || text.trim().toUpperCase().startsWith("MULTIPOLYGON");
        // 외곽선 단위로 자른다: GeoJSON은 "]]", WKT는 ")"
        String[] parts = wkt ? text.split("\\)") : text.split("(?<=])\\s*]");
        Pattern pairPattern = wkt ? WKT_PAIR : JSON_PAIR;
        for (String part : parts) {
            List<GeoPoint> ring = new ArrayList<>();
            Matcher matcher = pairPattern.matcher(part);
            while (matcher.find()) {
                double a = Double.parseDouble(matcher.group(1));
                double b = Double.parseDouble(matcher.group(2));
                if (Math.abs(a) > 180 || Math.abs(b) > 180) {
                    return new ArrayList<>();
                }
                ring.add(new GeoPoint(Math.min(a, b), Math.max(a, b)));
            }
            if (ring.size() >= 3) {
                rings.add(ring);
            }
        }
        return rings;
    }
}
