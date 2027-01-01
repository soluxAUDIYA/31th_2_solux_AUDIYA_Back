package com.solux31th.audiya.domain.guardian.repository;

import com.solux31th.audiya.domain.trip.entity.TripLocation;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class GuardianLocationRepository {
    private final EntityManager em;

    public Optional<TripLocation> findLatest(Long tripId, LocalDateTime cutoff) {
        return em.createQuery("""
                select p from TripLocation p
                where p.tripId = :tripId and p.recordedAt <= :cutoff
                order by p.recordedAt desc, p.id desc
                """, TripLocation.class)
                .setParameter("tripId", tripId)
                .setParameter("cutoff", cutoff)
                .setMaxResults(1)
                .getResultList().stream().findFirst();
    }
}
