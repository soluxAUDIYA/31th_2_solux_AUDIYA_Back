package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

// 임시 구현: 항상 기본 페르소나를 돌려준다
// TODO: persona 도메인 구현(#46) 후 실제 조회로 교체
@Component
@RequiredArgsConstructor
public class StubAiPersonaReader implements AiPersonaReader {

    private static final String DEFAULT_PERSONA_NAME = "기본 페르소나";

    private final AiCallProperties properties;

    @Override
    public PersonaSnapshot findPersonaFor(Long userId) {
        return new PersonaSnapshot(properties.defaultPersonaId(), DEFAULT_PERSONA_NAME);
    }

    @Override
    public PersonaProfile findProfile(Long userId, Long aiPersonaId) {
        return new PersonaProfile(aiPersonaId, DEFAULT_PERSONA_NAME, null, null);
    }
}
