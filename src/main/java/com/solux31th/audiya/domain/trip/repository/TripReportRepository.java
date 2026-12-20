package com.solux31th.audiya.domain.trip.repository;

import com.solux31th.audiya.domain.trip.entity.TripReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripReportRepository extends JpaRepository<TripReport, Long> {

    Optional<TripReport> findByTripId(Long tripId);

    // 귀가 기록 목록에서 여러 귀가의 리포트를 한 번에 조회
    List<TripReport> findByTripIdIn(Collection<Long> tripIds);
}
