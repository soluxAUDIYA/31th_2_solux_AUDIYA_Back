package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;

public interface EmergencyEventRepository extends JpaRepository<EmergencyEvent, Long> {

    Optional<EmergencyEvent> findFirstByTripIdAndStatusInOrderByIdDesc(
            Long tripId, Collection<EmergencyEvent.Status> statuses);
}
