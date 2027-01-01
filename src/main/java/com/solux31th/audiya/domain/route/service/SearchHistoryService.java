package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.request.SearchHistoryCreateRequest;
import com.solux31th.audiya.domain.route.dto.response.SearchHistoryCreateResponse;
import com.solux31th.audiya.domain.route.dto.response.SearchHistoryListResponse;
import com.solux31th.audiya.domain.route.entity.SearchHistory;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.SearchHistoryRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchHistoryService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final SearchHistoryRepository searchHistoryRepository;

    public SearchHistoryListResponse getHistories(Long userId, int size) {
        return SearchHistoryListResponse.from(
                searchHistoryRepository.findByUserIdAndDeletedAtIsNull(userId, PageRequest.of(0, size, LATEST_FIRST)));
    }

    @Transactional
    public SearchHistoryCreateResponse saveHistory(Long userId, SearchHistoryCreateRequest request) {
        SearchHistory history = SearchHistory.builder()
                .userId(userId)
                .keyword(request.keyword().trim())
                .placeName(request.placeName())
                .address(request.address())
                .latitude(request.latitude())
                .longitude(request.longitude())
                .build();
        return new SearchHistoryCreateResponse(searchHistoryRepository.save(history).getId());
    }

    @Transactional
    public void deleteHistory(Long userId, Long searchHistoryId) {
        SearchHistory history = searchHistoryRepository.findById(searchHistoryId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(RouteErrorCode.SEARCH_HISTORY_NOT_FOUND));
        if (!history.isOwnedBy(userId)) {
            throw new BusinessException(RouteErrorCode.SEARCH_HISTORY_ACCESS_DENIED);
        }
        history.delete(LocalDateTime.now());
    }
}
