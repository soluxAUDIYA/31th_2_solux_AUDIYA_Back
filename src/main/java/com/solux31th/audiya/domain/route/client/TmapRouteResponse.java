package com.solux31th.audiya.domain.route.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

// TMAP 보행자 경로 응답 (GeoJSON FeatureCollection) 중 사용하는 필드만 매핑한다.
// Point: 출발·도착·회전 지점 (첫 Point에 totalDistance, totalTime), LineString: 경로 좌표 [경도, 위도] 배열
@JsonIgnoreProperties(ignoreUnknown = true)
public record TmapRouteResponse(List<Feature> features) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feature(Geometry geometry, Properties properties) {
    }

    // coordinates: Point면 [x, y], LineString이면 [[x, y], ...]
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Geometry(String type, Object coordinates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Properties(
            Integer totalDistance,
            Integer totalTime,
            String description,
            Integer turnType,
            String pointType
    ) {
    }
}
