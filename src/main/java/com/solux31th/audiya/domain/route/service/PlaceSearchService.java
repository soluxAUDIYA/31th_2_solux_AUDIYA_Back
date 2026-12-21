package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.client.TmapClient;
import com.solux31th.audiya.domain.route.dto.response.PlaceSearchResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

// 목적지 장소 검색 (TMAP POI, 정확도순). lat·lng를 주면 각 장소까지의 거리를 함께 돌려준다
@Service
@RequiredArgsConstructor
public class PlaceSearchService {

    private static final int SEARCH_COUNT = 20;

    private final TmapClient tmapClient;

    public PlaceSearchResponse search(String keyword, BigDecimal lat, BigDecimal lng) {
        return PlaceSearchResponse.from(tmapClient.searchPois(keyword.trim(), SEARCH_COUNT), lat, lng);
    }
}
