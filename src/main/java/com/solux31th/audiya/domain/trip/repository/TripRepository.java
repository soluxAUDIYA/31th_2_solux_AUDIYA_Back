package com.solux31th.audiya.domain.trip.repository;

import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    // 행을 잠가서 조회한다. 같은 귀가에 대한 요청(AI 통화 시작 등)을 하나씩 처리할 때 쓴다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") Long id);

    boolean existsByUserIdAndStatusInAndDeletedAtIsNull(Long userId, Collection<TripStatus> statuses);

    Optional<Trip> findFirstByUserIdAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
            Long userId, Collection<TripStatus> statuses);
}
