package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.global.sms.SmsMessageType;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SosNotificationService {

    private final ObjectProvider<SosContactSource> contacts;
    private final GuardianLinkService links;
    private final ApplicationEventPublisher publisher;
    private final SmsService sms;
    private final EmergencyEventLogRepository logs;
    private final TaskExecutor applicationTaskExecutor;
    private final ObjectMapper mapper;
    private final SosResolutionNotificationService resolutionNotifications;

    String prepare(Long userId, EmergencyEvent event) {
        var source = contacts.getIfAvailable();
        if (source == null) {
            return "UNAVAILABLE";
        }
        List<SosContactSource.Recipient> recipients;
        try {
            recipients = source.eligibleContacts(userId);
        } catch (RuntimeException ex) {
            log.warn("SOS 수신 대상 조회 실패. 사건 ID={}", event.getId());
            return "UNAVAILABLE";
        }
        if (recipients == null) {
            return "UNAVAILABLE";
        }
        if (recipients.isEmpty()) {
            return "NO_ELIGIBLE_CONTACT";
        }
        if (!links.available()) {
            return "UNAVAILABLE";
        }

        var targets = new LinkedHashMap<String, SosContactSource.Recipient>();
        for (var recipient : recipients) {
            targets.putIfAbsent(recipient.phoneNumber(), recipient);
        }
        publisher.publishEvent(new Dispatch(event.getTripId(), event.getId(), List.copyOf(targets.values())));
        return "QUEUED";
    }

    record Dispatch(Long tripId, Long eventId, List<SosContactSource.Recipient> recipients) {}

    @TransactionalEventListener
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void dispatch(Dispatch dispatch) {
        try {
            applicationTaskExecutor.execute(() -> send(dispatch));
        } catch (TaskRejectedException ex) {
            log.warn("SOS 발송 작업 접수 실패. 사건 ID={}", dispatch.eventId());
            recordResult(dispatch, "FAILED", List.of());
        }
    }

    private void send(Dispatch dispatch) {
        var sentTokenIds = new ArrayList<Long>();
        for (var recipient : dispatch.recipients()) {
            try {
                var link = links.issue(dispatch.tripId(), dispatch.eventId(), recipient.contactId(), recipient.phoneNumber());
                var request = new SmsSendRequest(recipient.phoneNumber(), SmsMessageType.EMERGENCY,
                        "[어디야] 긴급 SOS 요청이 접수됐습니다. 상황 확인 " + link.url(),
                        "sos:" + dispatch.eventId() + ":" + recipient.contactId(), link.tokenId());
                if (sms.send(request).success()) {
                    sentTokenIds.add(link.tokenId());
                }
            } catch (RuntimeException ex) {
                log.warn("SOS 발송 처리 실패. 사건 ID={}, 오류 유형={}", dispatch.eventId(), ex.getClass().getSimpleName());
            }
        }
        String result = sentTokenIds.isEmpty() ? "FAILED"
                : sentTokenIds.size() == dispatch.recipients().size() ? "SENT" : "PARTIAL_FAILURE";
        recordResult(dispatch, result, sentTokenIds);
    }

    private void recordResult(Dispatch dispatch, String result, List<Long> sentTokenIds) {
        logs.save(EmergencyEventLog.record(dispatch.eventId(), "SMS_" + result, "ESCALATED",
                "sos-result:" + dispatch.eventId(), Instant.now(),
                mapper.writeValueAsString(new SentReceipt(List.copyOf(sentTokenIds)))));
        resolutionNotifications.onSosFinished(dispatch.eventId());
    }

    record SentReceipt(List<Long> sentTokenIds) {}
}
