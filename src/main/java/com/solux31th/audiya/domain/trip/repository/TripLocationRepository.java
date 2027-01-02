package com.solux31th.audiya.domain.trip.repository;

import com.solux31th.audiya.domain.trip.entity.TripLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TripLocationRepository extends JpaRepository<TripLocation, Long> {

    Optional<TripLocation> findFirstByTripIdOrderByRecordedAtDescIdDesc(Long tripId);

    List<TripLocation> findByTripIdOrderByRecordedAtAscIdAsc(Long tripId);
}
