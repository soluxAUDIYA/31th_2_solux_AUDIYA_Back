package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyReleaseRequest;
import com.solux31th.audiya.domain.emergency.dto.EmergencyReleaseResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent.Status;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.exception.ReleaseErrorCode;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmergencyReleaseService {

    private final EntityManager entityManager;
    private final EmergencyEventRepository events;
    private final EmergencyEventLogRepository logs;
    private final ObjectMapper mapper;

    @Transactional
    public EmergencyReleaseResponse release(Long userId, Long tripId, Long eventId,
                                            String key, EmergencyReleaseRequest request) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        if (key == null || !key.matches("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) {
            throw new BusinessException(ReleaseErrorCode.INVALID_IDEMPOTENCY_KEY);
        }

        // 수동 SOS와 동일하게 귀가 행부터 잠근 뒤 현재 사건과 마감 시각을 확인한다.
        Trip trip = entityManager.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (trip == null || trip.getDeletedAt() != null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        if (!userId.equals(trip.getUserId())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        String requestKey = "release:" + userId + ":" + UUID.fromString(key);
        var previous = logs.findBySourceEventKey(requestKey);
        if (previous.isPresent()) {
            var saved = mapper.readValue(previous.get().getDetail(), ReleaseReceipt.class);
            if (!saved.request().equals(request) || !saved.response().tripId().equals(tripId)
                    || !saved.response().emergencyEventId().equals(eventId)) {
                throw new BusinessException(ReleaseErrorCode.IDEMPOTENCY_CONFLICT);
            }
            return saved.response();
        }

        EmergencyEvent event = events.findById(eventId)
                .filter(value -> value.getTripId().equals(tripId))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
        boolean current = events.findFirstByTripIdAndStatusInOrderByIdDesc(tripId, List.of(Status.WATCH, Status.ESCALATED))
                .filter(value -> value.getId().equals(eventId)).isPresent();
        if (!current) {
            throw new BusinessException(ReleaseErrorCode.RELEASE_CONFLICT);
        }

        event.releaseByButton(request.expectedVersion(), Instant.now());
        try {
            events.flush();
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ReleaseErrorCode.VERSION_CONFLICT);
        }
        var response = EmergencyReleaseResponse.from(event);
        String detail = mapper.writeValueAsString(new ReleaseReceipt(request, response));
        logs.save(EmergencyEventLog.release(event, requestKey, detail));
        return response;
    }

    private record ReleaseReceipt(EmergencyReleaseRequest request, EmergencyReleaseResponse response) {}
}
