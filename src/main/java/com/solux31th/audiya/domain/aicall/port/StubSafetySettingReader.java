package com.solux31th.audiya.domain.aicall.port;

import org.springframework.stereotype.Component;

import java.util.Optional;

// 임시 구현: 항상 설정이 없는 것으로 돌려준다
// TODO: 안전 설정(#44) 머지 후 실제 조회로 교체
@Component
public class StubSafetySettingReader implements SafetySettingReader {

    @Override
    public Optional<SafetySnapshot> findFor(Long userId) {
        return Optional.empty();
    }
}
