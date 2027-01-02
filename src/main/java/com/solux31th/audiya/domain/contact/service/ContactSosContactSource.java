package com.solux31th.audiya.domain.contact.service;

import com.solux31th.audiya.domain.emergency.service.SosContactSource;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

// SOS 문자를 받을 연락처를 emergency 도메인에 넘긴다
// 대상 조건(인증 완료, 문자 수신 동의, 미삭제)과 우선순위 정렬은 ContactService.findSosContacts를 따른다
@Component
@RequiredArgsConstructor
public class ContactSosContactSource implements SosContactSource {

    private final ContactService contactService;

    @Override
    public List<Recipient> eligibleContacts(Long userId) {
        return contactService.findSosContacts(userId).stream()
                .map(contact -> new Recipient(contact.contactId(), contact.phoneNumber()))
                .toList();
    }
}
