package com.solux31th.audiya.domain.trip.repository;

import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    boolean existsByUserIdAndStatusInAndDeletedAtIsNull(Long userId, Collection<TripStatus> statuses);

    Optional<Trip> findFirstByUserIdAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long userId, Collection<TripStatus> statuses);

    // 귀가 기록 목록 (정렬은 Pageable로 전달)
    Page<Trip> findByUserIdAndDeletedAtIsNull(Long userId, Pageable pageable);

    // 상태를 바꾸는 요청(귀가 시작·종료, AI 통화 시작)용 조회. 행 잠금(SELECT ... FOR UPDATE)을 걸어
    // 같은 귀가에 대한 요청이 동시에 오면 먼저 온 요청이 커밋할 때까지 뒤 요청이 기다린다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :tripId")
    Optional<Trip> findByIdForUpdate(@Param("tripId") Long tripId);
}
