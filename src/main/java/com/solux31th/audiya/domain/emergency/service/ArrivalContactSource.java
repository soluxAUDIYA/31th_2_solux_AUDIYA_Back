package com.solux31th.audiya.domain.emergency.service;

import java.util.List;

public interface ArrivalContactSource {
    // 도착 알림 설정과 인증·동의가 유효한 수신 대상만 제공한다.
    Selection select(Long userId);

    record Selection(boolean enabled, List<Recipient> recipients) {}
    record Recipient(Long contactId, String phoneNumber) {}
}
