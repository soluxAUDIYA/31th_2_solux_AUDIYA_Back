package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.persona.entity.AiPersona;
import com.solux31th.audiya.domain.persona.entity.AiSetting;
import com.solux31th.audiya.domain.persona.entity.PersonaName;
import com.solux31th.audiya.domain.persona.exception.PersonaException;
import com.solux31th.audiya.domain.persona.repository.AiPersonaRepository;
import com.solux31th.audiya.domain.persona.repository.AiSettingRepository;
import com.solux31th.audiya.domain.persona.repository.PersonaNameRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// persona 도메인에 저장된 선택과 이름을 읽는다
@Component
@RequiredArgsConstructor
public class JpaAiPersonaReader implements AiPersonaReader {

    private final AiSettingRepository settingRepository;
    private final PersonaNameRepository nameRepository;
    private final AiPersonaRepository personaRepository;
    private final AiCallProperties properties;

    // 통화 시작 트랜잭션에 참여한다. 그쪽처럼 BusinessException에는 롤백하지 않는다
    @Override
    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public PersonaSnapshot findPersonaFor(Long userId) {
        AiPersona persona = settingRepository.findByUser_Id(userId)
                .map(AiSetting::getPersona)
                .orElseGet(this::findDefaultPersona);
        // 사용자가 바꾼 이름이 있으면 그 이름을 쓴다
        String name = nameRepository.findByUser_IdAndPersona_Id(userId, persona.getId())
                .map(PersonaName::getName)
                .orElse(persona.getDefaultName());
        return new PersonaSnapshot(persona.getId(), name);
    }

    private AiPersona findDefaultPersona() {
        return personaRepository.findById(properties.defaultPersonaId())
                .orElseThrow(() -> new BusinessException(PersonaException.PERSONA_NOT_FOUND));
    }
}
