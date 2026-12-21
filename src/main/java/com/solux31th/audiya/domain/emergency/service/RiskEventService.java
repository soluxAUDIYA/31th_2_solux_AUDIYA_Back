package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.dto.RiskEventResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.entity.RiskEventReceipt;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.repository.RiskEventReceiptRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RiskEventService {
    private final EntityManager em;
    private final EmergencyService emergency;
    private final EmergencyEventRepository events;
    private final EmergencyEventLogRepository logs;
    private final RiskEventReceiptRepository receipts;
    private final SosNotificationService notifications;
    private final ObjectMapper mapper;

    @Transactional
    public RiskEventResponse receive(Long tripId, RiskEventRequest request) {
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (trip == null || trip.getDeletedAt() != null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        String payload = mapper.writeValueAsString(request);
        var previous = receipts.findByEventId(request.eventId());
        if (previous.isPresent()) {
            return previous.get().replay(tripId, payload);
        }

        Instant now = Instant.now();
        EmergencyEvent event = null;
        if (active(trip)) {
            var current = emergency.activeEvent(tripId);
            event = current.orElseGet(() -> events.save(EmergencyEvent.watch(
                    tripId, request.type(), request.occurredAt())));
            String before = current.isEmpty() ? "NORMAL" : event.getStatus().name();
            logs.save(EmergencyEventLog.record(event.getId(), request.type(), before, event.getStatus(),
                    "risk:" + request.eventId(), request.occurredAt(), payload));
            if (current.isEmpty()) {
                logs.save(EmergencyEventLog.record(event.getId(), "CHECK_IN", "WATCH", event.getStatus(),
                        "check-in:" + event.getId(), now, null));
            }
        }
        return receipts.save(new RiskEventReceipt(request.eventId(), tripId, payload, now, event)).response(false);
    }

    public Optional<RiskEventResponse> replay(Long tripId, RiskEventRequest request) {
        return receipts.findByEventId(request.eventId())
                .map(saved -> saved.replay(tripId, mapper.writeValueAsString(request)));
    }

    // 위험 감지와 구분해 AI 안전 확인에서 무응답이 확정된 시점에 호출한다.
    @Transactional
    public void startCountdown(Long tripId, Long eventId) {
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (!active(trip)) {
            return;
        }
        var current = emergency.activeEvent(tripId);
        if (current.isEmpty() || !current.get().getId().equals(eventId)) {
            return;
        }
        EmergencyEvent event = current.get();
        Instant now = Instant.now();
        if (event.startCountdown(now)) {
            logs.save(EmergencyEventLog.record(eventId, "NO_RESPONSE", "WATCH", event.getStatus(),
                    "no-response:" + eventId, now, null));
        }
    }

    @Transactional
    public void expire(Long tripId, Long eventId) {
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        EmergencyEvent event = events.findById(eventId).orElse(null);
        Instant now = Instant.now();
        if (event == null || !tripId.equals(event.getTripId()) || !event.due(now)) {
            return;
        }
        if (!active(trip)) {
            event.endWithTrip(now);
            logs.save(EmergencyEventLog.record(eventId, "TRIP_END", "WATCH", event.getStatus(),
                    "trip-end:" + eventId, now, null));
            return;
        }
        event.escalate(now);
        logs.save(EmergencyEventLog.record(eventId, "AUTO_SOS", "WATCH", "auto-sos:" + eventId, now, null));
        String notification = notifications.prepare(trip.getUserId(), event);
        logs.save(EmergencyEventLog.record(eventId, "SMS_" + notification, "ESCALATED",
                "sos-notify:" + eventId, now, null));
    }

    private boolean active(Trip trip) {
        return trip != null && trip.getDeletedAt() == null
                && (trip.getStatus() == TripStatus.READY || trip.getStatus() == TripStatus.IN_PROGRESS);
    }
}
