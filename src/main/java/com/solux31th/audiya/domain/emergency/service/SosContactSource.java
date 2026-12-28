package com.solux31th.audiya.domain.emergency.service;

import java.util.List;

public interface SosContactSource {
    // Contact에서 인증 완료, 수신 동의, 미삭제 조건을 만족한 연락처만 제공한다.
    List<Recipient> eligibleContacts(Long userId);

    record Recipient(Long contactId, String phoneNumber) {}
}
