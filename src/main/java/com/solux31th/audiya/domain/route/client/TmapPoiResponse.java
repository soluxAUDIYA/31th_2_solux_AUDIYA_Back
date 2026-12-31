package com.solux31th.audiya.domain.route.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

// TMAP 장소(POI) 통합 검색 응답 중 사용하는 필드만 매핑한다. 숫자도 문자열로 내려온다.
@JsonIgnoreProperties(ignoreUnknown = true)
public record TmapPoiResponse(SearchPoiInfo searchPoiInfo) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SearchPoiInfo(Pois pois) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Pois(List<Poi> poi) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Poi(
            String id,
            String name,
            String frontLat,
            String frontLon,
            String noorLat,
            String noorLon,
            String upperAddrName,
            String middleAddrName,
            String lowerAddrName,
            String detailAddrName,
            String firstNo,
            String secondNo,
            // centerLat/centerLon을 보내면 중심 좌표로부터의 거리(km)
            String radius,
            NewAddressList newAddressList
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NewAddressList(List<NewAddress> newAddress) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record NewAddress(String fullAddressRoad) {
    }
}
