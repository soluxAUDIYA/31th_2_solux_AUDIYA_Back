package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent.Status;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmergencyService {

    private final TripRepository tripRepository;
    private final EmergencyEventRepository eventRepository;
    private final EmergencyEventLogRepository logRepository;

    public EmergencyStateResponse getState(Long userId, Long tripId) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        Trip trip = tripRepository.findById(tripId)
                .filter(value -> value.getDeletedAt() == null)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
        if (!userId.equals(trip.getUserId())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        return eventRepository.findFirstByTripIdAndStatusInOrderByIdDesc(
                        tripId, List.of(Status.WATCH, Status.ESCALATED))
                .map(this::activeState)
                .orElseGet(() -> EmergencyStateResponse.normal(tripId));
    }

    private EmergencyStateResponse activeState(EmergencyEvent event) {
        Set<String> triggers = new LinkedHashSet<>();
        triggers.add(event.getTriggerType());
        Instant requestedAt = null;
        String checkInStatus = null;
        for (EmergencyEventLog log : logRepository.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(event.getId())) {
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
        // 발송 이력 연동 전에는 사건 격상만으로 문자 접수 여부를 판단할 수 없다.
        return new EmergencyStateResponse(event.getTripId(), event.getId(), event.getStatus().name(),
                event.getVersion(), checkInStatus, requestedAt, watching ? event.getCheckInDeadlineAt() : null,
                Instant.now(), List.copyOf(triggers), watching ? "NOT_REQUESTED" : "UNKNOWN");
    }
}
