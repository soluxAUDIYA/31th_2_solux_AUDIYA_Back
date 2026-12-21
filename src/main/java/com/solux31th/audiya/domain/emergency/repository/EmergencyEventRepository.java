package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EmergencyEventRepository extends JpaRepository<EmergencyEvent, Long> {

    Optional<EmergencyEvent> findFirstByTripIdAndStatusInOrderByIdDesc(
            Long tripId, Collection<EmergencyEvent.Status> statuses);

    interface Deadline {
        Long getId();
        Long getTripId();
    }

    List<Deadline> findByStatusAndCheckInDeadlineAtLessThanEqualOrderByCheckInDeadlineAtAsc(
            EmergencyEvent.Status status, Instant now);
}
