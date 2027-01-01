package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.support.PathCodec;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

// 후보 경로 (안심 경로가 있으면 먼저). recommended: 화면의 "추천" 표시 대상
// 안심 경로가 최단 경로보다 안전하지 않으면 최단 경로 하나만 내려가고 그 경로가 추천된다
public record RouteCandidatesResponse(Long tripId, List<RouteItem> routes) {

    public static RouteCandidatesResponse of(Long tripId, List<Route> routes) {
        boolean hasSafe = routes.stream().anyMatch(route -> route.getRouteType() == RouteType.SAFE);
        List<RouteItem> items = routes.stream()
                .sorted(Comparator.comparing((Route route) -> route.getRouteType() != RouteType.SAFE))
                .map(route -> RouteItem.of(route, hasSafe ? route.getRouteType() == RouteType.SAFE : true))
                .toList();
        return new RouteCandidatesResponse(tripId, items);
    }

    // totalDistance: 미터, totalTime: 초, brightRatio: %, path: [[경도, 위도], ...]
    public record RouteItem(
            Long routeId,
            RouteType routeType,
            Integer totalDistance,
            Integer totalTime,
            BigDecimal safetyScore,
            Integer cctvCount,
            BigDecimal brightRatio,
            boolean hasAccidentZone,
            boolean recommended,
            List<List<Double>> path
    ) {
        static RouteItem of(Route route, boolean recommended) {
            return new RouteItem(route.getId(), route.getRouteType(), route.getTotalDistance(), route.getTotalTime(),
                    route.getSafetyScore(), route.getCctvCount(), route.getBrightRatio(), route.isHasAccidentZone(),
                    recommended, PathCodec.toCoordinates(PathCodec.decode(route.getPath())));
        }
    }
}
