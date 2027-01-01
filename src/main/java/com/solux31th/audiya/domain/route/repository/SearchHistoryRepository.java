package com.solux31th.audiya.domain.route.repository;

import com.solux31th.audiya.domain.route.entity.SearchHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SearchHistoryRepository extends JpaRepository<SearchHistory, Long> {

    // 최근 검색 목록 (정렬·개수는 Pageable로 전달)
    List<SearchHistory> findByUserIdAndDeletedAtIsNull(Long userId, Pageable pageable);
}
