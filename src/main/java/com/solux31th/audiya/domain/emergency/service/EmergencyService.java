package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent.Status;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmergencyService {

    private final TripRepository tripRepository;
    private final EmergencyEventRepository eventRepository;
    private final EmergencyEventLogRepository logRepository;

    public EmergencyStateResponse getState(Long userId, Long tripId) {
        requireOwner(userId, tripId);
        return currentState(tripId);
    }

    public Optional<EmergencySnapshot> streamUpdate(Long userId, Long tripId, String lastId) {
        Trip trip = requireOwner(userId, tripId);
        boolean ended = trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.CANCELLED;
        String id = tripId + ":" + (ended ? "end" : logRepository.latestLogId(tripId));
        if (!ended && id.equals(lastId)) {
            return Optional.empty();
        }
        return Optional.of(new EmergencySnapshot(id, currentState(tripId), ended));
    }

    private Trip requireOwner(Long userId, Long tripId) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return tripRepository.findById(tripId)
                .filter(trip -> trip.getDeletedAt() == null && userId.equals(trip.getUserId()))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    }

    private EmergencyStateResponse currentState(Long tripId) {
        return activeEvent(tripId)
                .map(event -> state(event, null))
                .orElseGet(() -> EmergencyStateResponse.normal(tripId));
    }

    Optional<EmergencyEvent> activeEvent(Long tripId) {
        return eventRepository.findFirstByTripIdAndStatusInOrderByIdDesc(
                tripId, List.of(Status.WATCH, Status.ESCALATED));
    }

    EmergencyStateResponse state(EmergencyEvent event, String manualNotification) {
        String notification = event.getStatus() == Status.WATCH ? "NOT_REQUESTED" : "UNKNOWN";
        Set<String> triggers = new LinkedHashSet<>();
        triggers.add(event.getTriggerType());
        Instant requestedAt = null;
        String checkInStatus = null;
        for (EmergencyEventLog log : logRepository.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(event.getId())) {
            if (log.getEventType().startsWith("SMS_")) {
                notification = log.getEventType().substring(4);
            }
            switch (log.getEventType()) {
                case "SCREAM", "KEYWORD_DANGER", "OFF_ROUTE", "STOPPED", "MANUAL_SOS" ->
                        triggers.add(log.getEventType());
                case "CHECK_IN" -> {
                    requestedAt = log.getOccurredAt();
                    checkInStatus = "PENDING";
                }
                case "NO_RESPONSE" -> checkInStatus = "NO_RESPONSE";
                case "SAFE_RESPONSE", "KEYWORD_RELEASE" -> checkInStatus = "CONFIRMED";
            }
        }

        boolean watching = event.getStatus() == Status.WATCH;
        if (manualNotification != null) {
            triggers.add("MANUAL_SOS");
            notification = manualNotification;
        }
        return new EmergencyStateResponse(event.getTripId(), event.getId(), event.getStatus().name(),
                event.getVersion(), checkInStatus, requestedAt, watching ? event.getCheckInDeadlineAt() : null,
                Instant.now(), List.copyOf(triggers), notification);
    }
}
