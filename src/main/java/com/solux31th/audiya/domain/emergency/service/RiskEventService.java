package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.dto.RiskEventResponse;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.entity.RiskEventReceipt;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.repository.RiskEventReceiptRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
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
    private final Validator validator;
    private final PlatformTransactionManager transactionManager;
    private final AutoSosReadiness autoSosReadiness;
    private int initialWaitSeconds;

    @Value("${app.emergency.initial-wait-seconds:15}")
    void setInitialWaitSeconds(int seconds) {
        if (seconds <= 0) {
            throw new IllegalArgumentException("최초 응답 대기 시간은 0초보다 길어야 합니다.");
        }
        initialWaitSeconds = seconds;
    }

    // Trip 위치 저장 트랜잭션이 끝난 뒤 호출한다. 실패한 접수는 롤백 후 별도 트랜잭션에서 재조회한다.
    public RiskEventResponse receive(Long tripId, RiskEventRequest request) {
        if (tripId == null || request == null || !validator.validate(request).isEmpty()) {
            throw new BusinessException(CommonErrorCode.VALIDATION_FAILED);
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalTransactionStateException("위치 저장 트랜잭션 종료 후 위험 이벤트를 전달해 주세요.");
        }

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        try {
            try {
                return transaction.execute(status -> receiveInTransaction(tripId, request));
            } catch (DataIntegrityViolationException ex) {
                return transaction.execute(status -> replay(tripId, request).orElseThrow(() -> ex));
            }
        } catch (DataAccessException | TransactionException | PersistenceException ex) {
            throw new BusinessException(EmergencyErrorCode.RISK_EVENT_UNAVAILABLE);
        }
    }

    private RiskEventResponse receiveInTransaction(Long tripId, RiskEventRequest request) {
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (trip == null || trip.getDeletedAt() != null) {
            throw new BusinessException(EmergencyErrorCode.TRIP_NOT_FOUND);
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
            // 신규 위험 확인만 차단한다. 재시도·이미 열린 사건·기존 마감 처리는 유지한다.
            if (current.isEmpty() && autoSosReadiness.status() != AutoSosReadiness.Status.READY) {
                throw new BusinessException(EmergencyErrorCode.AUTO_SOS_UNAVAILABLE);
            }
            event = current.orElseGet(() -> events.save(EmergencyEvent.watch(
                    tripId, request.type(), request.occurredAt(), now, initialWaitSeconds)));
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

    private Optional<RiskEventResponse> replay(Long tripId, RiskEventRequest request) {
        return receipts.findByEventId(request.eventId())
                .map(saved -> saved.replay(tripId, mapper.writeValueAsString(request)));
    }

    @Transactional
    public void expire(Long tripId, Long eventId) {
        // 잠금 충돌 시 다른 귀가의 마감 처리를 지연시키지 않고 다음 실행에서 재시도한다.
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE,
                Map.of("jakarta.persistence.lock.timeout", 0));
        EmergencyEvent event = events.findById(eventId).orElse(null);
        Instant now = Instant.now();
        if (event == null || !tripId.equals(event.getTripId()) || event.getStatus() != EmergencyEvent.Status.WATCH
                || event.getCheckInDeadlineAt() == null || now.isBefore(event.countdownStartsAt())) {
            return;
        }
        if (!active(trip)) {
            event.endWithTrip(now);
            logs.save(EmergencyEventLog.record(eventId, "TRIP_END", "WATCH", event.getStatus(),
                    "trip-end:" + eventId, now, null));
            return;
        }
        // 스케줄러가 늦게 실행돼도 최초 접수 시 정한 최종 마감은 연장하지 않는다.
        String key = "no-response:" + eventId;
        if (logs.findBySourceEventKey(key).isEmpty()) {
            logs.save(EmergencyEventLog.record(eventId, "NO_RESPONSE", "WATCH", event.getStatus(),
                    key, event.countdownStartsAt(), null));
        }
        if (!event.due(now)) {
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
