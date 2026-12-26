package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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

    @Query("""
            select e.id as id, e.tripId as tripId from EmergencyEvent e
            where e.status = :status and e.checkInDeadlineAt <= :countdownLimit
              and (e.checkInDeadlineAt <= :now or not exists (
                  select 1 from EmergencyEventLog l
                  where l.emergencyEventId = e.id and l.eventType = 'NO_RESPONSE'))
            order by e.checkInDeadlineAt
            """)
    List<Deadline> findPendingDeadlines(EmergencyEvent.Status status, Instant now, Instant countdownLimit);
}
