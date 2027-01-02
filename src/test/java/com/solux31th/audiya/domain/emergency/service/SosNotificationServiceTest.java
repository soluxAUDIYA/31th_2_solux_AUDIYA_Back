package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.util.List;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class SosNotificationServiceTest {
    private final SosContactSource source = mock();
    private final GuardianLinkService links = mock();
    private final ApplicationEventPublisher publisher = mock();
    private final SmsService sms = mock();
    private final EmergencyEventLogRepository logs = mock();
    private final TaskExecutor executor = mock();
    private final SosResolutionNotificationService resolution = mock();
    private final SosNotificationService service;
    private final EmergencyEvent event = mock();

    @SuppressWarnings("unchecked")
    SosNotificationServiceTest() {
        ObjectProvider<SosContactSource> contacts = mock(ObjectProvider.class);
        when(contacts.getIfAvailable()).thenReturn(source);
        service = new SosNotificationService(contacts, links, publisher, sms, logs, executor, new ObjectMapper(), resolution);
        when(event.getId()).thenReturn(10L);
        when(event.getTripId()).thenReturn(12L);
    }

    @Test
    void skipsDispatchWhenNoContactsAreEligible() {
        when(source.eligibleContacts(7L)).thenReturn(List.of());
        assertEquals("NO_ELIGIBLE_CONTACT", service.prepare(7L, event));
        verifyNoInteractions(links, publisher, executor, sms, logs);
    }

    @Test
    void recordsSuccessAfterAllRecipientsAreSent() {
        when(sms.send(any())).thenReturn(SmsSendResult.success("ok"));
        checkDispatch("SMS_SENT", List.of(101L, 102L));
    }

    @Test
    void continuesAfterOneRecipientFails() {
        when(sms.send(any())).thenThrow(new IllegalStateException()).thenReturn(SmsSendResult.success("ok"));
        checkDispatch("SMS_PARTIAL_FAILURE", List.of(102L));
    }

    @Test
    void recordsFailureWhenAllSendsFail() {
        when(sms.send(any())).thenReturn(SmsSendResult.fail("FAIL", "발송 실패"));
        checkDispatch("SMS_FAILED", List.of());
    }

    @Test
    void recordsFailureWhenExecutorRejectsTask() {
        doThrow(new TaskRejectedException("rejected")).when(executor).execute(any());
        service.dispatch(prepare());
        verifyNoInteractions(sms);
        verify(logs).save(argThat(log -> "SMS_FAILED".equals(log.getEventType())));
    }

    private SosNotificationService.Dispatch prepare() {
        when(source.eligibleContacts(7L)).thenReturn(List.of(
                new SosContactSource.Recipient(1L, "01000000001"),
                new SosContactSource.Recipient(2L, "01000000002")));
        when(links.available()).thenReturn(true);
        assertEquals("QUEUED", service.prepare(7L, event));
        var dispatch = ArgumentCaptor.forClass(SosNotificationService.Dispatch.class);
        verify(publisher).publishEvent(dispatch.capture());
        return dispatch.getValue();
    }

    private void checkDispatch(String expected, List<Long> expectedTokenIds) {
        when(links.issue(anyLong(), anyLong(), anyLong(), anyString()))
                .thenReturn(new GuardianLinkService.Link(101L, "https://example.invalid/sos"),
                        new GuardianLinkService.Link(102L, "https://example.invalid/sos"));
        service.dispatch(prepare());
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(executor).execute(task.capture());
        verifyNoInteractions(sms, logs);
        task.getValue().run();
        verify(sms, times(2)).send(any());
        var captor = ArgumentCaptor.forClass(com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog.class);
        verify(logs).save(captor.capture());
        var entry = captor.getValue();
        assertEquals(expected, entry.getEventType());
        assertEquals("sos-result:10", entry.getSourceEventKey());
        assertEquals(expectedTokenIds, new ObjectMapper()
                .readValue(entry.getDetail(), SosNotificationService.SentReceipt.class).sentTokenIds());
        verify(resolution).onSosFinished(10L);
    }
}
