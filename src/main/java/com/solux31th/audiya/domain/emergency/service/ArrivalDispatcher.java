package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.ArrivalDelivery;
import com.solux31th.audiya.domain.emergency.repository.ArrivalDeliveryRepository;
import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.sms.SmsMessageType;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArrivalDispatcher {
    private final ArrivalDeliveryRepository deliveries;
    private final TripRepository trips;
    private final ObjectProvider<ArrivalContactSource> contacts;
    private final GuardianLinkService links;
    private final SmsService sms;
    private final AtomicBoolean running = new AtomicBoolean();

    // SMS 응답을 기다리는 동안 자동 SOS 마감 처리를 막지 않는다.
    @Scheduled(fixedDelay = 2000, initialDelay = 2000)
    public void poll() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        Thread.startVirtualThread(() -> {
            try {
                // 발송 도중 서버가 중단된 경우에는 중복 발송을 피하기 위해 결과 미확인으로 남긴다.
                deliveries.markStale(Instant.now().minusSeconds(300));
                for (var job : deliveries.findTop50ByStatusOrderByRequestedAtAsc("QUEUED")) {
                    dispatch(job);
                }
            } catch (RuntimeException ex) {
                log.error("도착 알림 작업 처리 오류: {}", ex.getClass().getSimpleName());
            } finally {
                running.set(false);
            }
        });
    }

    public void dispatch(ArrivalDelivery job) {
        String key = job.getRequestKey();
        if (deliveries.claim(key, Instant.now()) == 0) {
            return;
        }
        SmsSendResult result;
        try {
            result = send(job);
        } catch (RuntimeException ex) {
            log.warn("도착 알림 발송 실패. 귀가 ID={}, 오류 유형={}", job.getTripId(), ex.getClass().getSimpleName());
            result = SmsSendResult.fail("DISPATCH_ERROR", "도착 알림 발송 실패");
        }
        deliveries.finish(key, result.success() ? "SENT" : "FAILED",
                result.success() ? Instant.now() : null, result.errorCode());
    }

    private SmsSendResult send(ArrivalDelivery job) {
        var trip = trips.findById(job.getTripId())
                .filter(t -> t.getDeletedAt() == null && t.getStatus() == TripStatus.COMPLETED).orElseThrow();
        var selection = contacts.getObject().select(trip.getUserId());
        if (!selection.enabled()) {
            return SmsSendResult.fail("SKIPPED_DISABLED", "도착 알림 해제");
        }
        var target = selection.recipients().stream()
                .filter(r -> job.getContactId().equals(r.contactId())).findFirst().orElse(null);
        if (target == null) {
            return SmsSendResult.fail("NO_ELIGIBLE_CONTACT", "수신 대상 없음");
        }
        var link = links.issueReport(job.getTripId(), target.contactId(), target.phoneNumber());
        return sms.send(new SmsSendRequest(target.phoneNumber(), SmsMessageType.ARRIVAL,
                "[어디야] 안전하게 도착했습니다. 귀가 리포트 확인 " + link.url(), job.getRequestKey(), link.tokenId()));
    }
}
