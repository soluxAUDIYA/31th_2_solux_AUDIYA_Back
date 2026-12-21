package com.solux31th.audiya.domain.route.client;

import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

// TMAP Open API 호출. 키가 없거나 호출에 실패하면 MAP_API_ERROR(502)
@Slf4j
@Component
public class TmapClient {

    private static final String APP_KEY_HEADER = "appKey";
    private static final String COORD_TYPE = "WGS84GEO";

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

    private void checkAppKey() {
        if (appKey == null || appKey.isBlank()) {
            log.warn("TMAP 앱 키(TMAP_APP_KEY)가 설정되지 않았습니다.");
            throw new BusinessException(RouteErrorCode.MAP_API_ERROR);
        }
    }
}
