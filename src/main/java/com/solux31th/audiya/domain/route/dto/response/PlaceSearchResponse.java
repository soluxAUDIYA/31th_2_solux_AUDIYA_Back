package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.client.TmapPoiResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// 목적지 장소 검색 결과. distance(미터)는 현재 위치(lat, lng)를 보냈을 때만 값이 있다
// 현재 위치가 있으면 가까운 순, 없으면 TMAP 정확도순이다.
// 정렬은 TMAP이 돌려준 후보(최대 20개) 안에서만 하므로, 전체 장소 중 가장 가까운 순서를 보장하지는 않는다.
public record PlaceSearchResponse(List<PlaceItem> places) {

    private static final double EARTH_RADIUS_M = 6_371_000;

    public static PlaceSearchResponse from(List<TmapPoiResponse.Poi> pois, BigDecimal lat, BigDecimal lng) {
        Stream<PlaceItem> items = pois.stream()
                .map(poi -> PlaceItem.from(poi, lat, lng))
                .filter(item -> item.latitude() != null && item.longitude() != null);
        if (lat != null && lng != null) {
            // 안정 정렬이라 거리가 같으면 TMAP 순서를 유지한다
            items = items.sorted(Comparator.comparing(PlaceItem::distance,
                    Comparator.nullsLast(Comparator.naturalOrder())));
        }
        return new PlaceSearchResponse(items.toList());
    }

    public record PlaceItem(
            String placeName,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            Integer distance
    ) {
        static PlaceItem from(TmapPoiResponse.Poi poi, BigDecimal centerLat, BigDecimal centerLng) {
            // 입구 좌표(front)를 우선 쓰고 없으면 중심 좌표(noor)를 쓴다
            BigDecimal lat = firstNumber(poi.frontLat(), poi.noorLat());
            BigDecimal lng = firstNumber(poi.frontLon(), poi.noorLon());
            Integer distance = lat == null || lng == null || centerLat == null || centerLng == null
                    ? null
                    : distanceMeters(centerLat.doubleValue(), centerLng.doubleValue(), lat.doubleValue(), lng.doubleValue());
            return new PlaceItem(poi.name(), address(poi), scale(lat), scale(lng), distance);
        }

        private static String address(TmapPoiResponse.Poi poi) {
            if (poi.newAddressList() != null && poi.newAddressList().newAddress() != null) {
                String road = poi.newAddressList().newAddress().stream()
                        .map(TmapPoiResponse.NewAddress::fullAddressRoad)
                        .filter(value -> value != null && !value.isBlank())
                        .findFirst()
                        .orElse(null);
                if (road != null) {
                    return road;
                }
            }
            String lotNumber = isBlank(poi.firstNo()) ? null
                    : isBlank(poi.secondNo()) || "0".equals(poi.secondNo()) ? poi.firstNo()
                    : poi.firstNo() + "-" + poi.secondNo();
            String joined = Stream.of(poi.upperAddrName(), poi.middleAddrName(), poi.lowerAddrName(),
                            poi.detailAddrName(), lotNumber)
                    .filter(Objects::nonNull)
                    .filter(value -> !value.isBlank())
                    .collect(Collectors.joining(" "));
            return joined.isBlank() ? null : joined;
        }

        private static BigDecimal firstNumber(String... values) {
            for (String value : values) {
                if (!isBlank(value)) {
                    try {
                        return new BigDecimal(value.trim());
                    } catch (NumberFormatException ignored) {
                        // 다음 값을 사용한다
                    }
                }
            }
            return null;
        }

        // 두 좌표 사이 거리 (미터, haversine)
        private static int distanceMeters(double lat1, double lng1, double lat2, double lng2) {
            double dLat = Math.toRadians(lat2 - lat1);
            double dLng = Math.toRadians(lng2 - lng1);
            double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                    + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                    * Math.sin(dLng / 2) * Math.sin(dLng / 2);
            return (int) Math.round(2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(h))));
        }

        private static BigDecimal scale(BigDecimal value) {
            return value == null ? null : value.setScale(7, RoundingMode.HALF_UP);
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }
    }
}
