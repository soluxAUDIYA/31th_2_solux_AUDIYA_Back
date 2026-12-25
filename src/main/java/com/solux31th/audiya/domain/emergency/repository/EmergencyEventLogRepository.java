package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmergencyEventLogRepository extends JpaRepository<EmergencyEventLog, Long> {

    List<EmergencyEventLog> findByEmergencyEventIdOrderByOccurredAtAscIdAsc(Long emergencyEventId);

    Optional<EmergencyEventLog> findBySourceEventKey(String sourceEventKey);
}
