package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.guardian.repository.GuardianAccessTokenRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SosResolutionNotificationServiceTest {
    private final EmergencyEventLogRepository logs = mock();
    private final EntityManager em = mock();
    private final PlatformTransactionManager tx = mock();
    private final GuardianAccessTokenRepository tokens = mock();
    private final TripRepository trips = mock();
    private final SosContactSource source = mock();
    private final ObjectProvider<SosContactSource> contacts = mock();
    private final ObjectProvider<LocalSmsSender> local = mock();
    private final SmsService sms = mock();
    private final ApplicationEventPublisher publisher = mock();
    private final TaskExecutor executor = mock();
    private final ObjectMapper mapper = new ObjectMapper();
    private final SosResolutionNotificationService service = new SosResolutionNotificationService(
            logs, em, tx, tokens, trips, contacts, local, sms, publisher, executor, mapper);
    private final Map<String, EmergencyEventLog> saved = new HashMap<>();
    private final EmergencyEvent event = EmergencyEvent.manualSos(12L, Instant.now());

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(event, "id", 41L);
        ReflectionTestUtils.setField(event, "version", 3L);
        when(em.find(EmergencyEvent.class, 41L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(event);
        when(tx.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        when(contacts.getIfAvailable()).thenReturn(source);
        when(logs.findBySourceEventKey(anyString())).thenAnswer(a -> Optional.ofNullable(saved.get(a.getArgument(0))));
        when(logs.save(any(EmergencyEventLog.class))).thenAnswer(a -> {
            EmergencyEventLog entry = a.getArgument(0);
            saved.put(entry.getSourceEventKey(), entry);
            return entry;
        });
        Trip trip = Trip.builder().userId(7L).build();
        when(trips.findById(12L)).thenReturn(Optional.of(trip));
        when(source.eligibleContacts(7L)).thenReturn(List.of(
                new SosContactSource.Recipient(1L, "01000000001"),
                new SosContactSource.Recipient(2L, "01000000002"),
                new SosContactSource.Recipient(3L, "01000000003")));
        when(tokens.findById(101L)).thenReturn(Optional.of(token(1L, 41L, "01000000001")));
        when(tokens.findById(102L)).thenReturn(Optional.of(token(2L, 41L, "01000000002")));
        save("sos-notify:41", "SMS_QUEUED", null);
    }

    private GuardianAccessToken token(Long contactId, Long eventId, String number) {
        return GuardianAccessToken.emergency("hash", 12L, eventId, contactId, number, Instant.now().plusSeconds(60));
    }

    private void save(String key, String type, String detail) {
        saved.put(key, EmergencyEventLog.record(41L, type, "ESCALATED", key, Instant.now(), detail));
    }

    private void result(String type, Long... ids) {
        save("sos-result:41", type, mapper.writeValueAsString(new SosNotificationService.SentReceipt(List.of(ids))));
    }

    private void release() {
        event.releaseByButton(3L, Instant.now());
        assertThat(service.prepare(event)).isEqualTo("QUEUED");
    }

    @Test
    void releaseBeforeSosResultWaitsThenSendsOnlyOriginalSuccessfulRecipientOnce() {
        release();
        verify(publisher).publishEvent(new SosResolutionNotificationService.Released(41L));
        verifyNoInteractions(sms);
        service.onSosFinished(41L);
        verifyNoInteractions(sms);
        result("SMS_PARTIAL_FAILURE", 101L);
        when(sms.send(any())).thenReturn(SmsSendResult.success("ok"));
        service.onSosFinished(41L);
        service.onSosFinished(41L);
        verify(sms).send(argThat(r -> r.phoneNumber().equals("01000000001")
                && r.requestKey().equals("sos-end:41:1") && r.guardianAccessTokenId() == null));
        verifyNoMoreInteractions(sms);
        assertThat(saved.get("sos-end-result:41").getEventType()).isEqualTo("SOS_END_SENT");
        assertThat(saved.get("sos-end-result:41").getNewStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
    }

    @Test
    void sosResultBeforeReleaseDoesNotSendUntilReleaseAndCurrentEligibilityIsRechecked() {
        result("SMS_SENT", 101L, 102L);
        service.onSosFinished(41L);
        verifyNoInteractions(sms);
        release();
        when(source.eligibleContacts(7L)).thenReturn(List.of(new SosContactSource.Recipient(1L, "01000000999")));
        service.onSosFinished(41L);
        verifyNoInteractions(sms);
        assertThat(saved.get("sos-end-result:41").getEventType()).isEqualTo("SOS_END_NO_ELIGIBLE_CONTACT");
    }

    @Test
    void failureIsRecordedWithoutReopeningResolvedEvent() {
        result("SMS_SENT", 101L, 102L);
        release();
        when(sms.send(any())).thenThrow(new IllegalStateException()).thenReturn(SmsSendResult.success("ok"));
        service.onSosFinished(41L);
        assertThat(event.getStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
        assertThat(saved.get("sos-end-result:41").getEventType()).isEqualTo("SOS_END_PARTIAL_FAILURE");
        verify(sms, times(2)).send(any());
    }

    @Test
    void localSenderOrUnconfirmedOriginalRecipientsAreNotTreatedAsRealSend() {
        event.releaseByButton(3L, Instant.now());
        when(local.getIfAvailable()).thenReturn(mock(LocalSmsSender.class));
        assertThat(service.prepare(event)).isEqualTo("UNAVAILABLE");
        when(local.getIfAvailable()).thenReturn(null);
        save("sos-result:41", "SMS_SENT", null);
        assertThat(service.prepare(event)).isEqualTo("UNAVAILABLE");
        service.onSosFinished(41L);
        verifyNoInteractions(sms, publisher);
    }

    @Test
    void rejectedExecutorRecordsFailureWithoutReopeningEvent() {
        result("SMS_SENT", 101L);
        release();
        doThrow(new org.springframework.core.task.TaskRejectedException("rejected")).when(executor).execute(any());
        service.afterRelease(new SosResolutionNotificationService.Released(41L));
        assertThat(event.getStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
        assertThat(saved.get("sos-end-rejected:41").getEventType()).isEqualTo("SOS_END_TASK_REJECTED");
        verifyNoInteractions(sms);
    }

    @Test
    void initialSosFailureDoesNotRequestTerminationText() {
        result("SMS_FAILED");
        event.releaseByButton(3L, Instant.now());
        assertThat(service.prepare(event)).isEqualTo("NOT_REQUESTED");
        verifyNoInteractions(publisher, sms);
    }

    @Test
    void tripEndDoesNotSendResolutionText() {
        result("SMS_SENT", 101L);
        event.endWithTrip(Instant.now());
        service.onSosFinished(41L);
        verifyNoInteractions(sms);
    }

    @Test
    void mismatchedEventTokenIsNotSent() {
        result("SMS_SENT", 103L);
        when(tokens.findById(103L)).thenReturn(Optional.of(token(3L, 42L, "01000000003")));
        release();
        service.onSosFinished(41L);
        verifyNoInteractions(sms);
    }
}
