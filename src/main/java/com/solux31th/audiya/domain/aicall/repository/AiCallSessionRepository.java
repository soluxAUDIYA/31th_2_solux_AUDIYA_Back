package com.solux31th.audiya.domain.aicall.repository;

import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AiCallSessionRepository extends JpaRepository<AiCallSession, Long> {

    // 종료 처리용. 행을 잠가서 같은 세션을 동시에 종료해도 처음 기록한 종료 정보가 덮어써지지 않게 한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<AiCallSession> findByTripIdAndStatus(Long tripId, AiCallStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AiCallSession s where s.id = :id")
    Optional<AiCallSession> findByIdForUpdate(@Param("id") Long id);

    // from 이후에 시작한 통화 시간의 합 (초). 진행 중인 통화는 통화 시간이 없어 합계에 들어가지 않는다
    @Query("""
            select coalesce(sum(s.durationSeconds), 0)
            from AiCallSession s
            where s.userId = :userId and s.startedAt >= :from
            """)
    long sumDurationSeconds(@Param("userId") Long userId, @Param("from") LocalDateTime from);
}
