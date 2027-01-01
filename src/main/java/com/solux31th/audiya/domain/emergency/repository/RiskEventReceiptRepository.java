package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.RiskEventReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RiskEventReceiptRepository extends JpaRepository<RiskEventReceipt, Long> {
    Optional<RiskEventReceipt> findByEventId(String eventId);
}
