package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.guardian.service.GuardianLinkService;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import com.solux31th.audiya.global.sms.SmsSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AutoSosReadiness {

    enum Status { DISABLED, CONTACT_UNAVAILABLE, SMS_SENDER_UNAVAILABLE, LINK_UNAVAILABLE, CHECK_FAILED, READY }

    private final ObjectProvider<SosContactSource> contacts;
    private final ObjectProvider<SmsSender> senders;
    private final GuardianLinkService links;
    private boolean enabled;

    @Value("${app.emergency.auto-sos-enabled:false}")
    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    Status status() {
        if (!enabled) return Status.DISABLED;
        try {
            if (contacts.getIfAvailable() == null) return Status.CONTACT_UNAVAILABLE;
            var sender = senders.getIfAvailable();
            if (sender == null || sender instanceof LocalSmsSender) return Status.SMS_SENDER_UNAVAILABLE;
            if (!links.available()) return Status.LINK_UNAVAILABLE;
            return Status.READY;
        } catch (RuntimeException ex) {
            return Status.CHECK_FAILED;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reportStartupStatus() {
        var status = status();
        if (status == Status.READY) {
            log.info("자동 SOS 신규 접수 활성화: 설정 및 연동 빈 준비 확인");
        } else {
            log.warn("자동 SOS 신규 접수 비활성화: {}", status);
        }
    }
}
