package com.solux31th.audiya.domain.route.dto;

import com.solux31th.audiya.domain.route.client.TmapPoiResponse;
import com.solux31th.audiya.domain.route.dto.response.PlaceSearchResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceSearchResponseTest {

    @Test
    @DisplayName("도로명 주소가 있으면 도로명 주소를, 현재 위치를 보내면 거리(m)를 돌려준다")
    void mapsRoadAddressAndDistance() {
        TmapPoiResponse.Poi poi = poi("37.5448", "126.9721", null,
                new TmapPoiResponse.NewAddressList(List.of(new TmapPoiResponse.NewAddress("서울 용산구 한강대로 지하 306"))));

        PlaceSearchResponse.PlaceItem item = PlaceSearchResponse
                .from(List.of(poi), new BigDecimal("37.5465"), new BigDecimal("126.9648"))
                .places().get(0);

        assertThat(item.placeName()).isEqualTo("숙대입구역");
        assertThat(item.address()).isEqualTo("서울 용산구 한강대로 지하 306");
        assertThat(item.latitude()).isEqualByComparingTo(new BigDecimal("37.5448"));
        assertThat(item.distance()).isBetween(660, 680);
    }

    @Test
    @DisplayName("도로명 주소가 없으면 지번 주소를 조합하고, 좌표가 없는 장소는 뺀다")
    void fallsBackToLotAddressAndSkipsMissingCoordinates() {
        TmapPoiResponse.Poi withLot = poi("37.5448", "126.9721", null, null);
        TmapPoiResponse.Poi noCoordinate = poi(null, null, null, null);

        List<PlaceSearchResponse.PlaceItem> places =
                PlaceSearchResponse.from(List.of(withLot, noCoordinate), null, null).places();

        assertThat(places).hasSize(1);
        assertThat(places.get(0).address()).isEqualTo("서울 용산구 남영동 12-3");
        assertThat(places.get(0).distance()).isNull();
    }

    @Test
    @DisplayName("현재 위치를 보내면 가까운 순으로, 보내지 않으면 TMAP 순서 그대로 돌려준다")
    void sortsByDistanceOnlyWithCurrentLocation() {
        TmapPoiResponse.Poi far = named("먼 곳", "37.5600", "126.9648");
        TmapPoiResponse.Poi near = named("가까운 곳", "37.5466", "126.9648");

        List<PlaceSearchResponse.PlaceItem> sorted = PlaceSearchResponse
                .from(List.of(far, near), new BigDecimal("37.5465"), new BigDecimal("126.9648")).places();
        List<PlaceSearchResponse.PlaceItem> unsorted =
                PlaceSearchResponse.from(List.of(far, near), null, null).places();

        assertThat(sorted).extracting(PlaceSearchResponse.PlaceItem::placeName).containsExactly("가까운 곳", "먼 곳");
        assertThat(unsorted).extracting(PlaceSearchResponse.PlaceItem::placeName).containsExactly("먼 곳", "가까운 곳");
    }

    private TmapPoiResponse.Poi named(String name, String lat, String lng) {
        return new TmapPoiResponse.Poi("1", name, lat, lng, null, null,
                "서울", "용산구", "청파동", "", "1", "0", null, null);
    }

    private TmapPoiResponse.Poi poi(String lat, String lng, String radius, TmapPoiResponse.NewAddressList newAddress) {
        return new TmapPoiResponse.Poi("1", "숙대입구역", lat, lng, null, null,
                "서울", "용산구", "남영동", "", "12", "3", radius, newAddress);
    }
}
