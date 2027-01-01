package com.solux31th.audiya.domain.aicall.port;

import java.util.Optional;

// 사용자의 안전 설정 조회
public interface SafetySettingReader {

    // 설정하지 않았으면 비어 있다
    Optional<SafetySnapshot> findFor(Long userId);
}
