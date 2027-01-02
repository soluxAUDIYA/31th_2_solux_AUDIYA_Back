package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.guardian.repository.GuardianAccessTokenRepository;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import com.solux31th.audiya.global.sms.SmsMessageType;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SosResolutionNotificationService {

    private final EmergencyEventLogRepository logs;
    private final EntityManager entityManager;
    private final PlatformTransactionManager transactionManager;
    private final GuardianAccessTokenRepository tokens;
    private final TripRepository trips;
    private final ObjectProvider<SosContactSource> contacts;
    private final ObjectProvider<LocalSmsSender> localSender;
    private final SmsService sms;
    private final ApplicationEventPublisher publisher;
    private final TaskExecutor applicationTaskExecutor;
    private final ObjectMapper mapper;

    // 해제 트랜잭션에서는 발송하지 않고, 이미 접수된 SOS의 결과를 기다린다.
    public String prepare(EmergencyEvent event) {
        try {
            if (localSender.getIfAvailable() != null || contacts.getIfAvailable() == null) return "UNAVAILABLE";
        } catch (RuntimeException ex) {
            log.warn("SOS 종료 문자 연동 확인 실패. 사건 ID={}", event.getId());
            return "UNAVAILABLE";
        }
        var initial = logs.findBySourceEventKey("sos-notify:" + event.getId()).orElse(null);
        if (initial == null || "SMS_UNAVAILABLE".equals(initial.getEventType())) return "UNAVAILABLE";
        if (!"SMS_QUEUED".equals(initial.getEventType())) return "NOT_REQUESTED";
        var result = logs.findBySourceEventKey("sos-result:" + event.getId()).orElse(null);
        if (result != null && "SMS_FAILED".equals(result.getEventType())) return "NOT_REQUESTED";
        if (result != null && result.getDetail() == null) return "UNAVAILABLE";
        logs.save(EmergencyEventLog.record(event.getId(), "SOS_END_REQUESTED", "RESOLVED",
                EmergencyEvent.Status.RESOLVED, "sos-end-request:" + event.getId(), Instant.now(), null));
        publisher.publishEvent(new Released(event.getId()));
        return "QUEUED";
    }

    record Released(Long eventId) {}

    @TransactionalEventListener
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void afterRelease(Released released) {
        try {
            applicationTaskExecutor.execute(() -> onSosFinished(released.eventId()));
        } catch (RuntimeException ex) {
            log.warn("SOS 종료 문자 작업 접수 실패. 사건 ID={}", released.eventId());
            try {
                logs.save(EmergencyEventLog.record(released.eventId(), "SOS_END_TASK_REJECTED", "RESOLVED",
                        EmergencyEvent.Status.RESOLVED, "sos-end-rejected:" + released.eventId(), Instant.now(), null));
            } catch (RuntimeException failure) {
                log.warn("SOS 종료 문자 작업 실패 이력 저장 실패. 사건 ID={}", released.eventId());
            }
        }
    }

    // 해제와 SOS 발송 완료 중 어느 쪽이 먼저 발생해도 마지막에 종료 문자를 시도한다.
    void onSosFinished(Long eventId) {
        try {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            Claim claim = tx.execute(status -> claim(eventId));
            if (claim != null) send(claim);
        } catch (RuntimeException ex) {
            log.warn("SOS 종료 문자 처리 실패. 사건 ID={}, 오류 유형={}", eventId, ex.getClass().getSimpleName());
        }
    }

    private Claim claim(Long eventId) {
        var event = entityManager.find(EmergencyEvent.class, eventId, LockModeType.PESSIMISTIC_WRITE);
        if (event == null || event.getStatus() != EmergencyEvent.Status.RESOLVED
                || !"USER_CANCEL".equals(event.getResolutionReason()) || event.getEscalatedAt() == null
                || logs.findBySourceEventKey("sos-end-request:" + eventId).isEmpty()
                || logs.findBySourceEventKey("sos-end-claim:" + eventId).isPresent()) return null;
        var result = logs.findBySourceEventKey("sos-result:" + eventId).orElse(null);
        if (result == null || result.getDetail() == null
                || !List.of("SMS_SENT", "SMS_PARTIAL_FAILURE").contains(result.getEventType())) return null;
        var receipt = mapper.readValue(result.getDetail(), SosNotificationService.SentReceipt.class);
        if (receipt == null || receipt.sentTokenIds() == null || receipt.sentTokenIds().isEmpty()) return null;
        logs.save(EmergencyEventLog.record(eventId, "SOS_END_QUEUED", "RESOLVED",
                EmergencyEvent.Status.RESOLVED, "sos-end-claim:" + eventId, Instant.now(), null));
        return new Claim(eventId, event.getTripId(), List.copyOf(receipt.sentTokenIds()));
    }

    private void send(Claim claim) {
        String result = "UNAVAILABLE";
        try {
            var trip = trips.findById(claim.tripId()).filter(t -> !t.isDeleted()).orElse(null);
            var source = contacts.getIfAvailable();
            if (trip != null && source != null && localSender.getIfAvailable() == null) {
                var eligible = source.eligibleContacts(trip.getUserId());
                if (eligible != null) {
                    int attempted = 0;
                    int sent = 0;
                    var numbers = new HashSet<String>();
                    for (Long tokenId : claim.tokenIds()) {
                        var token = tokens.findById(tokenId).orElse(null);
                        if (token == null || !"EMERGENCY".equals(token.getPurpose())
                                || !claim.eventId().equals(token.getEmergencyEventId())
                                || !claim.tripId().equals(token.getTripId())) continue;
                        if (eligible.stream().noneMatch(r -> r.contactId().equals(token.getContactId())
                                && r.phoneNumber().equals(token.getRecipientPhoneNumber()))) continue;
                        if (!numbers.add(token.getRecipientPhoneNumber())) continue;
                        attempted++;
                        try {
                            if (sms.send(SmsSendRequest.of(token.getRecipientPhoneNumber(), SmsMessageType.EMERGENCY,
                                    "[어디야] 사용자 요청으로 긴급 SOS 상황이 해제되었습니다.",
                                    "sos-end:" + claim.eventId() + ":" + token.getContactId())).success()) sent++;
                        } catch (RuntimeException ex) {
                            log.warn("SOS 종료 문자 발송 실패. 사건 ID={}", claim.eventId());
                        }
                    }
                    result = attempted == 0 ? "NO_ELIGIBLE_CONTACT" : sent == 0 ? "FAILED"
                            : sent == attempted ? "SENT" : "PARTIAL_FAILURE";
                }
            }
        } catch (RuntimeException ex) {
            log.warn("SOS 종료 문자 수신 대상 확인 실패. 사건 ID={}", claim.eventId());
        }
        logs.save(EmergencyEventLog.record(claim.eventId(), "SOS_END_" + result, "RESOLVED",
                EmergencyEvent.Status.RESOLVED, "sos-end-result:" + claim.eventId(), Instant.now(), null));
    }

    private record Claim(Long eventId, Long tripId, List<Long> tokenIds) {}
}
