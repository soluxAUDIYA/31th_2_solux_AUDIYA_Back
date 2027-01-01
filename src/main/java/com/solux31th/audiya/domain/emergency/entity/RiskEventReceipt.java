package com.solux31th.audiya.domain.emergency.entity;

import com.solux31th.audiya.domain.emergency.dto.RiskEventResponse;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.global.exception.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

// 종료된 귀가의 무시된 이벤트도 사건을 만들지 않고 중복 여부를 확인한다.
@Entity
@Table(name = "emergency_risk_receipt")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RiskEventReceipt {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 95)
    private String eventId;

    @Column(nullable = false)
    private Long tripId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(nullable = false)
    private Instant receivedAt;

    private Long emergencyEventId;

    @Column(nullable = false, length = 20)
    private String state;

    public RiskEventReceipt(String eventId, Long tripId, String payload, Instant receivedAt, EmergencyEvent event) {
        this.eventId = eventId;
        this.tripId = tripId;
        this.payload = payload;
        this.receivedAt = receivedAt;
        this.emergencyEventId = event == null ? null : event.getId();
        this.state = event == null ? "NORMAL" : event.getStatus().name();
    }

    public RiskEventResponse replay(Long tripId, String payload) {
        if (!this.tripId.equals(tripId) || !this.payload.equals(payload)) {
            throw new BusinessException(EmergencyErrorCode.RISK_EVENT_CONFLICT);
        }
        return response(true);
    }

    public RiskEventResponse response(boolean duplicate) {
        return new RiskEventResponse(eventId, emergencyEventId != null, duplicate, emergencyEventId, state);
    }
}
