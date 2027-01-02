package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.ArrivalNotificationRequest;
import com.solux31th.audiya.domain.emergency.entity.ArrivalDelivery;
import com.solux31th.audiya.domain.emergency.entity.ArrivalReceipt;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.ArrivalDeliveryRepository;
import com.solux31th.audiya.domain.emergency.repository.ArrivalReceiptRepository;
import com.solux31th.audiya.domain.emergency.service.ArrivalContactSource.Recipient;
import com.solux31th.audiya.domain.emergency.service.ArrivalContactSource.Selection;
import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArrivalNotificationTest {
    private static final Instant ARRIVED = Instant.parse("2026-11-08T12:45:02Z");
    private static final ArrivalNotificationRequest REQUEST = new ArrivalNotificationRequest("done-12", ARRIVED);
    private static final Recipient CONTACT = new Recipient(3L, "01000000000");
    private final EntityManager em = mock(EntityManager.class);
    private final EmergencyService emergency = mock(EmergencyService.class);
    private final GuardianLinkService links = mock(GuardianLinkService.class);
    private final Trip trip = mock(Trip.class);
    private final ArrivalContactSource contacts = mock(ArrivalContactSource.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<ArrivalContactSource> provider = mock(ObjectProvider.class);
    private final ArrivalNotificationService service = new ArrivalNotificationService(
            em, mock(ArrivalReceiptRepository.class), emergency, provider, links);

    @BeforeEach
    void setUp() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(trip);
        when(trip.getUserId()).thenReturn(7L);
        when(trip.getStatus()).thenReturn(TripStatus.COMPLETED);
        when(trip.getEndedAt()).thenReturn(LocalDateTime.ofInstant(ARRIVED, ZoneId.systemDefault()));
        when(provider.getIfAvailable()).thenReturn(contacts);
        when(provider.getObject()).thenReturn(contacts);
    }

    @Test
    void comparesTripEndedAtUsingTheSameJvmZoneAsTripService() {
        TimeZone previous = TimeZone.getDefault();
        try {
            when(contacts.select(7L)).thenReturn(new Selection(false, List.of()));
            for (String zone : List.of("UTC", "Asia/Seoul")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                when(trip.getEndedAt()).thenReturn(LocalDateTime.ofInstant(ARRIVED, ZoneId.systemDefault()));
                assertThat(service.receive(12L, REQUEST).orElseThrow().notificationStatus()).isEqualTo("SKIPPED_DISABLED");
            }
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "123456900, 123456000",
            "123456900, 123457000",
            "123456499, 123456000",
            "123456500, 123457000",
            "999999900, 1000000000"
    })
    void acceptsOnlyPossibleMicrosecondStorageValues(long requestedNanos, long storedNanos) {
        when(contacts.select(7L)).thenReturn(new Selection(false, List.of()));
        when(trip.getEndedAt()).thenReturn(LocalDateTime.ofInstant(ARRIVED.plusNanos(storedNanos), ZoneId.systemDefault()));
        var request = new ArrivalNotificationRequest("done-12", ARRIVED.plusNanos(requestedNanos));
        assertThat(service.receive(12L, request).orElseThrow().notificationStatus()).isEqualTo("SKIPPED_DISABLED");
    }

    @ParameterizedTest
    @CsvSource({
            "123456000, 123457000",
            "123456499, 123457000",
            "123456900, 123458000",
            "123456900, 123455000"
    })
    void rejectsMicrosecondValuesThatCannotResultFromStorage(long requestedNanos, long storedNanos) {
        when(trip.getEndedAt()).thenReturn(LocalDateTime.ofInstant(ARRIVED.plusNanos(storedNanos), ZoneId.systemDefault()));
        var request = new ArrivalNotificationRequest("done-12", ARRIVED.plusNanos(requestedNanos));
        assertThatThrownBy(() -> service.receive(12L, request)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(emergency, contacts);
    }

    @Test
    void rejectsCancelledOrUnfinishedTripAndMismatchedTime() {
        var wrong = new ArrivalNotificationRequest("done-12", ARRIVED.plusSeconds(1));
        assertThatThrownBy(() -> service.receive(12L, wrong)).isInstanceOf(BusinessException.class);
        for (var status : List.of(TripStatus.CANCELLED, TripStatus.IN_PROGRESS, TripStatus.READY)) {
            when(trip.getStatus()).thenReturn(status);
            assertThatThrownBy(() -> service.receive(12L, REQUEST)).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(emergency, contacts);
    }

    @Test
    void skipsDisabledOrEmptySelectionWithoutIssuingLinks() {
        when(contacts.select(7L)).thenReturn(new Selection(false, List.of(CONTACT)), new Selection(true, List.of()));
        assertThat(service.receive(12L, REQUEST).orElseThrow().notificationStatus()).isEqualTo("SKIPPED_DISABLED");
        assertThat(service.receive(12L, REQUEST).orElseThrow().notificationStatus()).isEqualTo("NO_ELIGIBLE_CONTACT");
        verify(em, never()).persist(any(ArrivalDelivery.class));
        verifyNoInteractions(links);
    }

    @Test
    void missingContactIntegrationStillEndsActiveEventAndAllowsRetry() {
        var event = EmergencyEvent.watch(12L, "STOPPED", ARRIVED.minusSeconds(10), ARRIVED.minusSeconds(10), 15);
        when(emergency.activeEvent(12L)).thenReturn(Optional.of(event));
        when(provider.getIfAvailable()).thenReturn(null);
        assertThat(service.receive(12L, REQUEST)).isEmpty();
        assertThat(event.getStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
        verify(em).persist(any(EmergencyEventLog.class));
        verify(em, never()).persist(any(ArrivalReceipt.class));
    }

    @Test
    void queuesEachContactOnceAndReplaysOriginalReceipt() {
        when(contacts.select(7L)).thenReturn(new Selection(true, List.of(CONTACT, CONTACT)));
        when(links.reportAvailable()).thenReturn(true);
        var first = service.receive(12L, REQUEST).orElseThrow();
        assertThat(first.notificationStatus()).isEqualTo("QUEUED");
        when(em.find(ArrivalReceipt.class, 12L)).thenReturn(
                new ArrivalReceipt(12L, "done-12", "QUEUED", first.requestedAt()));
        assertThat(service.receive(12L, REQUEST)).contains(first);
        verify(em).persist(any(ArrivalDelivery.class));
        verify(contacts).select(7L);
    }

    @Test
    void queuesAllEligibleContactsAndRechecksConsentBeforeMockSending() {
        var sos = mock(SosContactSource.class);
        var beans = new StaticListableBeanFactory();
        beans.addBean("sosContacts", sos);
        var source = new SosBasedArrivalContactSource(beans.getBeanProvider(SosContactSource.class));
        when(provider.getIfAvailable()).thenReturn(source);
        when(provider.getObject()).thenReturn(source);
        var first = new SosContactSource.Recipient(3L, "01000000000");
        var second = new SosContactSource.Recipient(4L, "01000000001");
        var third = new SosContactSource.Recipient(5L, "01000000002");
        when(sos.eligibleContacts(7L)).thenReturn(List.of(first, second, third));
        when(links.reportAvailable()).thenReturn(true);

        assertThat(service.receive(12L, REQUEST).orElseThrow().notificationStatus()).isEqualTo("QUEUED");
        var jobs = ArgumentCaptor.forClass(ArrivalDelivery.class);
        verify(em, times(3)).persist(jobs.capture());
        assertThat(jobs.getAllValues()).extracting(ArrivalDelivery::getContactId).containsExactly(3L, 4L, 5L);

        // 두 번째 연락처가 수신을 해제한 상황을 재현한다.
        when(sos.eligibleContacts(7L)).thenReturn(List.of(first, third));
        var deliveries = mock(ArrivalDeliveryRepository.class);
        var trips = mock(TripRepository.class);
        var sms = mock(SmsService.class);
        when(trips.findById(12L)).thenReturn(Optional.of(trip));
        when(deliveries.claim(anyString(), any())).thenReturn(1);
        when(links.issueReport(12L, 3L, first.phoneNumber()))
                .thenReturn(new GuardianLinkService.Link(8L, "https://example.invalid/report"));
        when(links.issueReport(12L, 5L, third.phoneNumber()))
                .thenReturn(new GuardianLinkService.Link(9L, "https://example.invalid/report"));
        when(sms.send(any())).thenReturn(SmsSendResult.success("mock-message"));

        var dispatcher = new ArrivalDispatcher(deliveries, trips, provider, links, sms);
        jobs.getAllValues().forEach(dispatcher::dispatch);
        var requests = ArgumentCaptor.forClass(SmsSendRequest.class);
        verify(sms, times(2)).send(requests.capture());
        assertThat(requests.getAllValues()).extracting(SmsSendRequest::phoneNumber)
                .containsExactly(first.phoneNumber(), third.phoneNumber());
        verify(links, never()).issueReport(eq(12L), eq(4L), anyString());
        verify(deliveries).finish("arrival:12:4", "FAILED", null, "NO_ELIGIBLE_CONTACT");
        verify(deliveries).finish(eq("arrival:12:3"), eq("SENT"), any(Instant.class), isNull());
        verify(deliveries).finish(eq("arrival:12:5"), eq("SENT"), any(Instant.class), isNull());
        verify(sos, times(4)).eligibleContacts(7L);
    }

    @Test
    void recordsProviderFailureWithoutResendingOrChangingTrip() {
        var deliveries = mock(ArrivalDeliveryRepository.class);
        var trips = mock(TripRepository.class);
        var sms = mock(SmsService.class);
        var dispatcher = new ArrivalDispatcher(deliveries, trips, provider, links, sms);
        var job = new ArrivalDelivery(12L, 3L, ARRIVED);
        when(deliveries.claim(eq("arrival:12:3"), any())).thenReturn(1, 0);
        when(trips.findById(12L)).thenReturn(Optional.of(trip));
        when(contacts.select(7L)).thenReturn(new Selection(true, List.of(CONTACT)));
        when(links.issueReport(12L, 3L, CONTACT.phoneNumber()))
                .thenReturn(new GuardianLinkService.Link(8L, "https://example.invalid/report"));
        when(sms.send(any())).thenReturn(SmsSendResult.fail("REJECTED", "발송 실패"));
        dispatcher.dispatch(job);
        dispatcher.dispatch(job);
        verify(sms).send(any());
        verify(deliveries).finish("arrival:12:3", "FAILED", null, "REJECTED");
        verify(trips, never()).save(any());
    }
}
