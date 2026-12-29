package com.solux31th.audiya.domain.route.client;

import com.solux31th.audiya.domain.route.support.GeoPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TmapRouteTest {

    @Test
    @DisplayName("LineString 좌표를 이어 붙이고, 첫 Point에서 총 거리·시간을 읽는다")
    void parse() {
        TmapRouteResponse response = new TmapRouteResponse(List.of(
                point(List.of(126.9648, 37.5465), new TmapRouteResponse.Properties(1100, 1080, "출발", 200, "SP")),
                line(List.of(List.of(126.9648, 37.5465), List.of(126.9650, 37.5470))),
                point(List.of(126.9650, 37.5470), new TmapRouteResponse.Properties(null, null, "우회전", 13, "GP")),
                line(List.of(List.of(126.9650, 37.5470), List.of(126.9660, 37.5480)))));

        TmapRoute route = TmapRoute.from("0", response);

        assertThat(route.totalDistance()).isEqualTo(1100);
        assertThat(route.totalTime()).isEqualTo(1080);
        // 이어지는 구간의 겹치는 점은 한 번만 들어간다
        assertThat(route.path()).containsExactly(
                new GeoPoint(37.5465, 126.9648), new GeoPoint(37.5470, 126.9650), new GeoPoint(37.5480, 126.9660));
        assertThat(route.guides()).extracting(TmapRoute.Guide::description).containsExactly("출발", "우회전");
    }

    private TmapRouteResponse.Feature point(List<Double> xy, TmapRouteResponse.Properties properties) {
        return new TmapRouteResponse.Feature(new TmapRouteResponse.Geometry("Point", xy), properties);
    }

    private TmapRouteResponse.Feature line(List<List<Double>> coordinates) {
        return new TmapRouteResponse.Feature(new TmapRouteResponse.Geometry("LineString", coordinates),
                new TmapRouteResponse.Properties(null, null, null, null, null));
    }
}
