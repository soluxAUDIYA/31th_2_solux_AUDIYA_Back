package com.solux31th.audiya.domain.aicall.repository;

import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AiCallSessionRepository extends JpaRepository<AiCallSession, Long> {

    List<AiCallSession> findByTripIdAndStatus(Long tripId, AiCallStatus status);

    // from 이후에 시작한 통화 시간의 합 (초). 진행 중인 통화는 통화 시간이 없어 합계에 들어가지 않는다
    @Query("""
            select coalesce(sum(s.durationSeconds), 0)
            from AiCallSession s
            where s.userId = :userId and s.startedAt >= :from
            """)
    long sumDurationSeconds(@Param("userId") Long userId, @Param("from") LocalDateTime from);
}
