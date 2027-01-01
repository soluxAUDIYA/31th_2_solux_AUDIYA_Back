package com.solux31th.audiya.domain.route.client;

import com.solux31th.audiya.domain.route.support.GeoPoint;

import java.util.ArrayList;
import java.util.List;

// TMAP 보행자 경로를 서비스에서 쓰기 좋게 정리한 결과
// totalDistance: 미터, totalTime: 초, guides: 회전 지점 안내 (AI 통화 안내 등에 사용)
public record TmapRoute(
        String searchOption,
        List<GeoPoint> path,
        int totalDistance,
        int totalTime,
        List<Guide> guides
) {

    public record Guide(GeoPoint point, String description, Integer turnType) {
    }

    public static TmapRoute from(String searchOption, TmapRouteResponse response) {
        List<GeoPoint> path = new ArrayList<>();
        List<Guide> guides = new ArrayList<>();
        int totalDistance = 0;
        int totalTime = 0;
        if (response != null && response.features() != null) {
            for (TmapRouteResponse.Feature feature : response.features()) {
                if (feature.geometry() == null) {
                    continue;
                }
                TmapRouteResponse.Properties properties = feature.properties();
                if ("Point".equals(feature.geometry().type())) {
                    GeoPoint point = toPoint(feature.geometry().coordinates());
                    if (properties != null && properties.totalDistance() != null) {
                        totalDistance = properties.totalDistance();
                        totalTime = properties.totalTime() == null ? 0 : properties.totalTime();
                    }
                    if (point != null && properties != null && properties.description() != null) {
                        guides.add(new Guide(point, properties.description(), properties.turnType()));
                    }
                } else if ("LineString".equals(feature.geometry().type())
                        && feature.geometry().coordinates() instanceof List<?> coordinates) {
                    for (Object coordinate : coordinates) {
                        GeoPoint point = toPoint(coordinate);
                        if (point != null && (path.isEmpty() || !path.get(path.size() - 1).equals(point))) {
                            path.add(point);
                        }
                    }
                }
            }
        }
        return new TmapRoute(searchOption, List.copyOf(path), totalDistance, totalTime, List.copyOf(guides));
    }

    // [경도, 위도] → GeoPoint
    private static GeoPoint toPoint(Object coordinate) {
        if (coordinate instanceof List<?> xy && xy.size() >= 2
                && xy.get(0) instanceof Number x && xy.get(1) instanceof Number y) {
            return new GeoPoint(y.doubleValue(), x.doubleValue());
        }
        return null;
    }
}
