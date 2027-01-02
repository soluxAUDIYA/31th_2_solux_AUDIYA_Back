package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationRequest;
import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationResponse;
import com.solux31th.audiya.domain.emergency.entity.ArrivalDelivery;
import com.solux31th.audiya.domain.emergency.entity.ArrivalReceipt;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.repository.ArrivalReceiptRepository;
import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArrivalNotificationService {
    private final EntityManager em;
    private final ArrivalReceiptRepository receipts;
    private final EmergencyService emergency;
    private final ObjectProvider<ArrivalContactSource> contacts;
    private final GuardianLinkService links;

    @Transactional
    public Optional<ArrivalNotificationResponse> receive(Long tripId, ArrivalNotificationRequest request) {
        Trip trip = em.find(Trip.class, tripId, LockModeType.PESSIMISTIC_WRITE);
        if (trip == null || trip.getDeletedAt() != null) {
            throw new BusinessException(CommonErrorCode.NOT_FOUND);
        }
        if (trip.getStatus() != TripStatus.COMPLETED || trip.getEndedAt() == null
                || !matchesArrivalTime(trip.getEndedAt().atZone(ZoneId.systemDefault()).toInstant(), request.arrivedAt())) {
            throw new BusinessException(EmergencyErrorCode.ARRIVAL_CONFLICT);
        }
        if (eventUsedByOtherTrip(tripId, request.eventId())) {
            throw new BusinessException(EmergencyErrorCode.ARRIVAL_CONFLICT);
        }
        ArrivalReceipt previous = em.find(ArrivalReceipt.class, tripId);
        if (previous != null) {
            return Optional.of(previous.response());
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        emergency.activeEvent(tripId).ifPresent(event -> {
            String before = event.getStatus().name();
            event.endWithTrip(now);
            em.persist(EmergencyEventLog.record(event.getId(), "TRIP_END", before, event.getStatus(),
                    "trip-end:" + event.getId(), now, null));
        });

        // 연동 준비 전에는 사건 종료만 커밋하고, Trip이 접수를 재시도할 수 있도록 한다.
        var source = contacts.getIfAvailable();
        if (source == null) {
            return Optional.empty();
        }
        ArrivalContactSource.Selection selection;
        try {
            selection = source.select(trip.getUserId());
        } catch (RuntimeException ex) {
            log.warn("도착 알림 수신 대상 조회 실패. 귀가 ID={}", tripId);
            return Optional.empty();
        }
        if (selection == null) {
            return Optional.empty();
        }
        String status;
        if (!selection.enabled()) {
            status = "SKIPPED_DISABLED";
        } else if (selection.recipients().isEmpty()) {
            status = "NO_ELIGIBLE_CONTACT";
        } else {
            if (!links.reportAvailable()) {
                return Optional.empty();
            }
            var ids = new HashSet<Long>();
            var phones = new HashSet<String>();
            for (var recipient : selection.recipients()) {
                if (ids.add(recipient.contactId()) && phones.add(recipient.phoneNumber())) {
                    em.persist(new ArrivalDelivery(tripId, recipient.contactId(), now));
                }
            }
            status = "QUEUED";
        }
        var receipt = new ArrivalReceipt(tripId, request.eventId(), status, now);
        em.persist(receipt);
        return Optional.of(receipt.response());
    }

    private static boolean matchesArrivalTime(Instant stored, Instant requested) {
        Instant truncated = requested.truncatedTo(ChronoUnit.MICROS);
        // DATETIME(6)은 나노초를 절삭하거나 반올림할 수 있다. 가능한 저장값만 허용한다.
        return stored.equals(truncated)
                || (requested.getNano() % 1_000 >= 500
                && stored.minus(1, ChronoUnit.MICROS).equals(truncated));
    }

    public boolean eventUsedByOtherTrip(Long tripId, String eventId) {
        return receipts.existsByEventIdAndTripIdNot(eventId, tripId);
    }
}
