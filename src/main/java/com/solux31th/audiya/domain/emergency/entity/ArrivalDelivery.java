package com.solux31th.audiya.domain.emergency.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Getter
@Table(indexes = @Index(name = "idx_arrival_pending", columnList = "status, requested_at"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArrivalDelivery {
    @Id
    private String requestKey;
    @Column(nullable = false)
    private Long tripId;
    @Column(nullable = false)
    private Long contactId;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;
    private Instant startedAt;
    private Instant sentAt;
    private String failureCode;

    public ArrivalDelivery(Long tripId, Long contactId, Instant requestedAt) {
        this.requestKey = "arrival:" + tripId + ":" + contactId;
        this.tripId = tripId;
        this.contactId = contactId;
        this.status = "QUEUED";
        this.requestedAt = requestedAt;
    }
}
