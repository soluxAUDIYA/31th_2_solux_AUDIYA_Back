package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.ArrivalDelivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface ArrivalDeliveryRepository extends JpaRepository<ArrivalDelivery, String> {
    List<ArrivalDelivery> findTop50ByStatusOrderByRequestedAtAsc(String status);

    @Transactional
    @Modifying
    @Query("update ArrivalDelivery d set d.status = 'SENDING', d.startedAt = :now "
            + "where d.requestKey = :key and d.status = 'QUEUED'")
    int claim(String key, Instant now);

    @Transactional
    @Modifying
    @Query("update ArrivalDelivery d set d.status = 'UNKNOWN' where d.status = 'SENDING' and d.startedAt < :cutoff")
    int markStale(Instant cutoff);

    @Transactional
    @Modifying
    @Query("""
            update ArrivalDelivery d set d.status = :status, d.sentAt = :sentAt, d.failureCode = :code
            where d.requestKey = :key and d.status in ('SENDING', 'UNKNOWN')
            """)
    int finish(String key, String status, Instant sentAt, String code);
}
