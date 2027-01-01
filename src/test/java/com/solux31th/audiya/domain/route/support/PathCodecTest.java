package com.solux31th.audiya.domain.route.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PathCodecTest {

    @Test
    @DisplayName("경로를 [[경도, 위도], ...] JSON으로 바꾸고 다시 읽을 수 있다")
    void roundTrip() {
        List<GeoPoint> path = List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.55, 126.96));

        String json = PathCodec.encode(path);

        assertThat(json).isEqualTo("[[126.9648000,37.5465000],[126.9600000,37.5500000]]");
        assertThat(PathCodec.decode(json)).isEqualTo(path);
        assertThat(PathCodec.toCoordinates(path).get(0)).containsExactly(126.9648, 37.5465);
    }

    @Test
    @DisplayName("값이 없으면 빈 경로")
    void decodeEmpty() {
        assertThat(PathCodec.decode(null)).isEmpty();
        assertThat(PathCodec.decode("[]")).isEmpty();
    }
}
