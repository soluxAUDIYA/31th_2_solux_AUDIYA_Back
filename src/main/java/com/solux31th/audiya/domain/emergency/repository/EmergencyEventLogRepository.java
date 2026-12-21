package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EmergencyEventLogRepository extends JpaRepository<EmergencyEventLog, Long> {

    List<EmergencyEventLog> findByEmergencyEventIdOrderByOccurredAtAscIdAsc(Long emergencyEventId);

    @Query("""
            select coalesce(max(l.id), 0) from EmergencyEventLog l
            join EmergencyEvent e on e.id = l.emergencyEventId
            where e.tripId = :tripId
            """)
    long latestLogId(Long tripId);

    Optional<EmergencyEventLog> findBySourceEventKey(String sourceEventKey);
}
