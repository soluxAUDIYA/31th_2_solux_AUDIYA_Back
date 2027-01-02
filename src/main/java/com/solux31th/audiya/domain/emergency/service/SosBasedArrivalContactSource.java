package com.solux31th.audiya.domain.emergency.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SosBasedArrivalContactSource implements ArrivalContactSource {

    private final ObjectProvider<SosContactSource> contacts;

    @Override
    public Selection select(Long userId) {
        // 도착 알림도 연락처별 SMS 수신 동의를 따르며 별도의 전체 알림 설정은 없다.
        var recipients = contacts.getObject().eligibleContacts(userId).stream()
                .map(contact -> new Recipient(contact.contactId(), contact.phoneNumber()))
                .toList();
        return new Selection(true, recipients);
    }
}
