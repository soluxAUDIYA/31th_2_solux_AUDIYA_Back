package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.entity.SearchHistory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

// 최근 검색 목록 (최신순)
public record SearchHistoryListResponse(List<SearchHistoryItem> histories) {

    public static SearchHistoryListResponse from(List<SearchHistory> histories) {
        return new SearchHistoryListResponse(histories.stream().map(SearchHistoryItem::from).toList());
    }

    public record SearchHistoryItem(
            Long searchHistoryId,
            String keyword,
            String placeName,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            LocalDateTime createdAt
    ) {
        static SearchHistoryItem from(SearchHistory history) {
            return new SearchHistoryItem(history.getId(), history.getKeyword(), history.getPlaceName(),
                    history.getAddress(), history.getLatitude(), history.getLongitude(), history.getCreatedAt());
        }
    }
}
