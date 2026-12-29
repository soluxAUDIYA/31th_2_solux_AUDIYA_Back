package com.solux31th.audiya.domain.route.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoUtilsTest {

    // 남북 약 390m, 동서 약 420m인 ㄱ자 경로
    private final List<GeoPoint> path = List.of(
            new GeoPoint(37.5465, 126.9648),
            new GeoPoint(37.5500, 126.9648),
            new GeoPoint(37.5500, 126.9600));

    @Test
    @DisplayName("10m 샘플링 간격은 10m를 넘지 않고 끝점을 포함한다")
    void sample() {
        List<GeoPoint> samples = GeoUtils.sample(path, 10);

        for (int i = 1; i < samples.size(); i++) {
            assertThat(GeoUtils.distance(samples.get(i - 1), samples.get(i))).isLessThanOrEqualTo(10.0001);
        }
        assertThat(samples.get(0)).isEqualTo(path.get(0));
        assertThat(samples.get(samples.size() - 1)).isEqualTo(path.get(2));
    }

    @Test
    @DisplayName("경로 옆 점은 경로까지 거리와 경로상 위치를 계산한다")
    void project() {
        GeoUtils.Projection projection = GeoUtils.project(path, new GeoPoint(37.5482, 126.9654));

        assertThat(projection.distanceToPath()).isCloseTo(53, within(2.0));
        assertThat(projection.distanceAlong()).isCloseTo(189, within(2.0));
    }

    @Test
    @DisplayName("끝점의 경로상 위치는 경로 전체 길이다")
    void projectEnd() {
        GeoUtils.Projection projection = GeoUtils.project(path, path.get(2));

        assertThat(projection.distanceToPath()).isCloseTo(0, within(0.01));
        assertThat(projection.distanceAlong()).isCloseTo(GeoUtils.length(path), within(0.01));
    }

    @Test
    @DisplayName("25m 구간으로 자르면 마지막 구간은 남은 길이만큼이다")
    void segments() {
        List<GeoPoint> straight = List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.5474, 126.9648));
        double total = GeoUtils.length(straight);

        List<GeoUtils.Segment> segments = GeoUtils.segments(straight, 25);

        assertThat(segments).hasSize((int) Math.ceil(total / 25));
        assertThat(segments.stream().mapToDouble(GeoUtils.Segment::length).sum()).isCloseTo(total, within(0.01));
        assertThat(GeoUtils.distance(segments.get(0).start(), segments.get(0).center())).isCloseTo(12.5, within(0.1));
    }

    @Test
    @DisplayName("다각형 안의 점과 다각형을 가로지르는 선분을 판정한다")
    void polygon() {
        List<GeoPoint> square = List.of(new GeoPoint(37.0, 127.0), new GeoPoint(37.0, 127.1),
                new GeoPoint(37.1, 127.1), new GeoPoint(37.1, 127.0));

        assertThat(GeoUtils.contains(square, new GeoPoint(37.05, 127.05))).isTrue();
        assertThat(GeoUtils.contains(square, new GeoPoint(37.2, 127.05))).isFalse();
        // 양 끝은 밖이지만 가로지르는 선분
        assertThat(GeoUtils.intersects(square, new GeoPoint(37.05, 126.9), new GeoPoint(37.05, 127.2))).isTrue();
        assertThat(GeoUtils.intersects(square, new GeoPoint(37.2, 126.9), new GeoPoint(37.2, 127.2))).isFalse();
    }
}
