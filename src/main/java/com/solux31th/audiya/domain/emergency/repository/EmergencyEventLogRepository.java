package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EmergencyEventLogRepository extends JpaRepository<EmergencyEventLog, Long> {

    List<EmergencyEventLog> findByEmergencyEventIdOrderByOccurredAtAscIdAsc(Long emergencyEventId);
}
