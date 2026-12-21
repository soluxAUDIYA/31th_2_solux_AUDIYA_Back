package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.SearchHistory;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.SearchHistoryRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class SearchHistoryServiceTest {

    @Mock
    private SearchHistoryRepository searchHistoryRepository;

    @InjectMocks
    private SearchHistoryService searchHistoryService;

    @Test
    @DisplayName("본인 기록을 삭제하면 deleted_at이 채워진다")
    void deleteHistory_success() {
        SearchHistory history = SearchHistory.builder().userId(1L).keyword("숙대입구").build();
        given(searchHistoryRepository.findById(3L)).willReturn(Optional.of(history));

        searchHistoryService.deleteHistory(1L, 3L);

        assertThat(history.isDeleted()).isTrue();
    }

    @Test
    @DisplayName("다른 사용자의 기록은 삭제할 수 없다")
    void deleteHistory_otherUser() {
        SearchHistory history = SearchHistory.builder().userId(2L).keyword("숙대입구").build();
        given(searchHistoryRepository.findById(3L)).willReturn(Optional.of(history));

        assertThatThrownBy(() -> searchHistoryService.deleteHistory(1L, 3L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.SEARCH_HISTORY_ACCESS_DENIED);
    }

    @Test
    @DisplayName("이미 삭제한 기록은 SEARCH_HISTORY_NOT_FOUND")
    void deleteHistory_alreadyDeleted() {
        SearchHistory history = SearchHistory.builder().userId(1L).keyword("숙대입구").build();
        history.delete(java.time.LocalDateTime.now());
        given(searchHistoryRepository.findById(3L)).willReturn(Optional.of(history));

        assertThatThrownBy(() -> searchHistoryService.deleteHistory(1L, 3L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.SEARCH_HISTORY_NOT_FOUND);
    }
}
