package com.solux31th.audiya.domain.route.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AccidentZonePolygonTest {

    @Test
    @DisplayName("GeoJSON Polygon을 [경도, 위도] 순서로 읽는다")
    void geoJson() {
        List<List<GeoPoint>> rings = AccidentZonePolygon.parse(
                "{\"type\":\"Polygon\",\"coordinates\":[[[126.96,37.54],[126.97,37.54],[126.97,37.55],[126.96,37.54]]]}");

        assertThat(rings).hasSize(1);
        assertThat(rings.get(0)).hasSize(4);
        assertThat(rings.get(0).get(1)).isEqualTo(new GeoPoint(37.54, 126.97));
    }

    @Test
    @DisplayName("MultiPolygon은 외곽선마다 나눈다")
    void multiPolygon() {
        List<List<GeoPoint>> rings = AccidentZonePolygon.parse(
                "[[[[126.96,37.54],[126.97,37.54],[126.97,37.55]]],[[[127.0,37.5],[127.01,37.5],[127.01,37.51]]]]");

        assertThat(rings).hasSize(2);
    }

    @Test
    @DisplayName("WKT POLYGON도 읽는다")
    void wkt() {
        List<List<GeoPoint>> rings = AccidentZonePolygon.parse("POLYGON((126.96 37.54, 126.97 37.54, 126.97 37.55, 126.96 37.54))");

        assertThat(rings).hasSize(1);
        assertThat(rings.get(0).get(0)).isEqualTo(new GeoPoint(37.54, 126.96));
    }

    @Test
    @DisplayName("위경도가 아닌 좌표나 빈 값은 빈 목록")
    void invalid() {
        assertThat(AccidentZonePolygon.parse("[[[953000.1,1950000.2],[953100.1,1950000.2],[953100.1,1950100.2]]]")).isEmpty();
        assertThat(AccidentZonePolygon.parse(null)).isEmpty();
    }
}
