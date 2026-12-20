package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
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
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ManualSosService {

    private final EntityManager entityManager;
    private final EmergencyService emergency;
    private final EmergencyEventRepository events;
    private final EmergencyEventLogRepository logs;
    private final SosNotificationService notifications;
    private final ObjectMapper mapper;

    @Transactional
    public EmergencyStateResponse request(Long userId, Long tripId, String key) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        String requestKey = requestKey(userId, key);

        // 사건이 아직 없는 경우에도 한 귀가에서 동시에 두 사건이 생기지 않도록 한다.
        Trip trip = entityManager.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (trip == null || trip.getDeletedAt() != null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        if (!userId.equals(trip.getUserId())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        var saved = logs.findBySourceEventKey(requestKey);
        if (saved.isPresent()) {
            var response = mapper.readValue(saved.get().getDetail(), EmergencyStateResponse.class);
            if (!tripId.equals(response.tripId())) {
                throw new BusinessException(EmergencyErrorCode.IDEMPOTENCY_CONFLICT);
            }
            return response;
        }
        if (trip.getStatus() != TripStatus.READY && trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(EmergencyErrorCode.TRIP_NOT_ACTIVE);
        }

        Instant now = Instant.now();
        var active = emergency.activeEvent(tripId);
        String previous = active.map(event -> event.getStatus().name()).orElse("NORMAL");
        EmergencyEvent event = active.orElseGet(() -> EmergencyEvent.manualSos(tripId, now));
        boolean repeated = event.getStatus() == EmergencyEvent.Status.ESCALATED && active.isPresent();
        String notification = null;
        if (!repeated) {
            if (active.isPresent()) {
                event.escalate(now);
            }
            events.saveAndFlush(event);
            notification = notifications.prepare(userId, event);
        }

        var response = emergency.state(event, notification);
        // 최초 응답을 보관해 재시도 시 이후 상태 변화와 무관하게 같은 결과를 반환한다.
        logs.save(EmergencyEventLog.record(event.getId(), repeated ? "SOS_RETRY" : "MANUAL_SOS",
                previous, requestKey, now, mapper.writeValueAsString(response)));
        if (!repeated) {
            logs.save(EmergencyEventLog.record(event.getId(), "SMS_" + notification, "ESCALATED",
                    "sos-notify:" + event.getId(), now, null));
        }
        return response;
    }

    private String requestKey(Long userId, String key) {
        if (key == null || !key.matches("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")) {
            throw new BusinessException(EmergencyErrorCode.INVALID_IDEMPOTENCY_KEY);
        }
        return "sos:" + userId + ":" + UUID.fromString(key);
    }
}
