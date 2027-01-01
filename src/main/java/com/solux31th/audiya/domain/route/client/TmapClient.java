package com.solux31th.audiya.domain.route.client;

import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// TMAP Open API 호출. 키가 없거나 호출에 실패하면 MAP_API_ERROR(502)
@Slf4j
@Component
public class TmapClient {

    private static final String APP_KEY_HEADER = "appKey";
    private static final String COORD_TYPE = "WGS84GEO";
    private static final int MAX_WAYPOINTS = 5;

    private final RestClient restClient;
    private final String appKey;

    public TmapClient(@Value("${app.tmap.base-url:https://apis.openapi.sk.com}") String baseUrl,
                      @Value("${app.tmap.app-key:}") String appKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
        this.appKey = appKey;
    }

    // 장소 통합 검색 (정확도순). 결과가 없으면 빈 목록
    // 거리순(searchtypCd=R)은 반경(radius)이 필수이고 가까운 주변 시설이 먼저 나와 목적지 검색에 맞지 않아 쓰지 않는다.
    // 현재 위치와의 거리는 PlaceSearchResponse에서 직접 계산한다.
    public List<TmapPoiResponse.Poi> searchPois(String keyword, int count) {
        checkAppKey();
        try {
            TmapPoiResponse response = restClient.get()
                    .uri(uriBuilder -> {
                        uriBuilder.path("/tmap/pois")
                                .queryParam("version", 1)
                                .queryParam("searchKeyword", "{keyword}")
                                .queryParam("searchType", "all")
                                .queryParam("page", 1)
                                .queryParam("count", count)
                                .queryParam("reqCoordType", COORD_TYPE)
                                .queryParam("resCoordType", COORD_TYPE)
                                .queryParam("multiPoint", "N");
                        // 검색어는 URI 변수로 넘겨 &, + 같은 문자까지 인코딩되게 한다
                        return uriBuilder.build(Map.of("keyword", keyword));
                    })
                    .header(APP_KEY_HEADER, appKey)
                    .retrieve()
                    .body(TmapPoiResponse.class);
            // 검색 결과가 없으면 TMAP은 본문 없이(204) 응답한다
            if (response == null || response.searchPoiInfo() == null || response.searchPoiInfo().pois() == null
                    || response.searchPoiInfo().pois().poi() == null) {
                return List.of();
            }
            return response.searchPoiInfo().pois().poi();
        } catch (RestClientException e) {
            log.warn("TMAP 장소 검색 실패: {}", e.getMessage());
            throw new BusinessException(RouteErrorCode.MAP_API_ERROR);
        }
    }

    // 보행자 경로 탐색. searchOption: 0 추천, 4 추천+대로우선, 10 최단, 30 최단+계단제외
    public TmapRoute findPedestrianRoute(GeoPoint origin, GeoPoint destination, String searchOption) {
        return findPedestrianRoute(origin, destination, searchOption, List.of());
    }

    // 경유지(passList, 최대 5개)를 거쳐 가는 보행자 경로
    public TmapRoute findPedestrianRoute(GeoPoint origin, GeoPoint destination, String searchOption,
                                         List<GeoPoint> waypoints) {
        checkAppKey();
        Map<String, String> body = new HashMap<>();
        body.put("startX", String.valueOf(origin.lng()));
        body.put("startY", String.valueOf(origin.lat()));
        body.put("endX", String.valueOf(destination.lng()));
        body.put("endY", String.valueOf(destination.lat()));
        // 이름은 필수 값이라 ASCII로 고정한다 (한글은 별도 인코딩이 필요하다)
        body.put("startName", "start");
        body.put("endName", "end");
        body.put("reqCoordType", COORD_TYPE);
        body.put("resCoordType", COORD_TYPE);
        body.put("searchOption", searchOption);
        if (!waypoints.isEmpty()) {
            // "경도,위도_경도,위도" 형식
            body.put("passList", waypoints.stream()
                    .limit(MAX_WAYPOINTS)
                    .map(point -> point.lng() + "," + point.lat())
                    .collect(Collectors.joining("_")));
        }
        try {
            TmapRouteResponse response = restClient.post()
                    .uri(uriBuilder -> uriBuilder.path("/tmap/routes/pedestrian").queryParam("version", 1).build())
                    .header(APP_KEY_HEADER, appKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(TmapRouteResponse.class);
            TmapRoute route = TmapRoute.from(searchOption, response);
            if (route.path().size() < 2) {
                throw new BusinessException(RouteErrorCode.MAP_API_ERROR);
            }
            return route;
        } catch (RestClientException e) {
            log.warn("TMAP 보행자 경로 탐색 실패 (searchOption={}): {}", searchOption, e.getMessage());
            throw new BusinessException(RouteErrorCode.MAP_API_ERROR);
        }
    }

    private void checkAppKey() {
        if (appKey == null || appKey.isBlank()) {
            log.warn("TMAP 앱 키(TMAP_APP_KEY)가 설정되지 않았습니다.");
            throw new BusinessException(RouteErrorCode.MAP_API_ERROR);
        }
    }
}
