package com.solux31th.audiya.domain.emergency.repository;

import com.solux31th.audiya.domain.emergency.entity.ArrivalReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArrivalReceiptRepository extends JpaRepository<ArrivalReceipt, Long> {
    boolean existsByEventIdAndTripIdNot(String eventId, Long tripId);
}
