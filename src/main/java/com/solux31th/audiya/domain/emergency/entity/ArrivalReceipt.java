package com.solux31th.audiya.domain.emergency.entity;

import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationResponse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArrivalReceipt {
    @Id
    private Long tripId;
    @Column(nullable = false, unique = true, length = 95)
    private String eventId;
    @Column(nullable = false, length = 32)
    private String status;
    @Column(nullable = false)
    private Instant requestedAt;

    public ArrivalReceipt(Long tripId, String eventId, String status, Instant requestedAt) {
        this.tripId = tripId;
        this.eventId = eventId;
        this.status = status;
        this.requestedAt = requestedAt;
    }

    public ArrivalNotificationResponse response() {
        return new ArrivalNotificationResponse(tripId, "ARRIVAL", status, requestedAt);
    }
}
