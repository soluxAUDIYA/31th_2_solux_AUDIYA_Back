package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import com.solux31th.audiya.global.sms.SmsSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AutoSosReadinessTest {

    private final ObjectProvider<SosContactSource> contacts = mock();
    private final ObjectProvider<SmsSender> senders = mock();
    private final GuardianLinkService links = mock();
    private final AutoSosReadiness readiness = new AutoSosReadiness(contacts, senders, links);
    private final SmsSender sender = mock();

    @Test
    void defaultIsDisabledEvenWhenIntegrationCouldBeReady() {
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.DISABLED);
        verifyNoInteractions(contacts, senders, links);
    }

    @Test
    void missingContactSourcePreventsActivation() {
        readiness.setEnabled(true);
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.CONTACT_UNAVAILABLE);
        verifyNoInteractions(senders, links);
    }

    @Test
    void noSenderOrLocalSenderIsNotProductionReady() {
        readiness.setEnabled(true);
        when(contacts.getIfAvailable()).thenReturn(mock(SosContactSource.class));
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.SMS_SENDER_UNAVAILABLE);
        when(senders.getIfAvailable()).thenReturn(new LocalSmsSender());
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.SMS_SENDER_UNAVAILABLE);
        verifyNoInteractions(links);
    }

    @Test
    void linkConfigurationAndAuthorizationMustBeReady() {
        enableWithSender();
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.LINK_UNAVAILABLE);
        when(links.available()).thenReturn(true);
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.READY);
        verifyNoInteractions(sender);
        when(links.available()).thenReturn(false);
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.LINK_UNAVAILABLE);
    }

    @Test
    void dependencyLookupFailureFailsClosed() {
        enableWithSender();
        when(links.available()).thenThrow(new IllegalStateException("failed"));
        assertThat(readiness.status()).isEqualTo(AutoSosReadiness.Status.CHECK_FAILED);
    }

    private void enableWithSender() {
        readiness.setEnabled(true);
        when(contacts.getIfAvailable()).thenReturn(mock(SosContactSource.class));
        when(senders.getIfAvailable()).thenReturn(sender);
    }
}
