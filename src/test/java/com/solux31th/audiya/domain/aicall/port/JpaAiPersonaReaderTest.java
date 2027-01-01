package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.aicall.config.AiCallProperties;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.persona.entity.AiPersona;
import com.solux31th.audiya.domain.persona.entity.AiSetting;
import com.solux31th.audiya.domain.persona.entity.PersonaName;
import com.solux31th.audiya.domain.persona.exception.PersonaException;
import com.solux31th.audiya.domain.persona.repository.AiPersonaRepository;
import com.solux31th.audiya.domain.persona.repository.AiSettingRepository;
import com.solux31th.audiya.domain.persona.repository.PersonaNameRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JpaAiPersonaReaderTest {

    private static final Long USER_ID = 1L;

    private final AiSettingRepository settingRepository = mock(AiSettingRepository.class);
    private final PersonaNameRepository nameRepository = mock(PersonaNameRepository.class);
    private final AiPersonaRepository personaRepository = mock(AiPersonaRepository.class);
    private final JpaAiPersonaReader reader = new JpaAiPersonaReader(settingRepository, nameRepository,
            personaRepository, new AiCallProperties("ws://ai", "unused", 60, 300, 1800, "model", 1L));

    private final User user = mock(User.class);
    private final AiPersona minji = new AiPersona(1L, "민지", "설명", "문구", null, "coral");
    private final AiPersona dad = new AiPersona(2L, "아빠", "설명", "문구", null, "ash");

    @Test
    void 선택한_페르소나를_돌려준다() {
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(new AiSetting(user, dad)));

        assertThat(reader.findPersonaFor(USER_ID)).isEqualTo(new PersonaSnapshot(2L, "아빠"));
    }

    @Test
    void 사용자가_바꾼_이름이_있으면_그_이름을_쓴다() {
        when(settingRepository.findByUser_Id(USER_ID)).thenReturn(Optional.of(new AiSetting(user, dad)));
        when(nameRepository.findByUser_IdAndPersona_Id(USER_ID, 2L))
                .thenReturn(Optional.of(new PersonaName(user, dad, "우리 아빠")));

        assertThat(reader.findPersonaFor(USER_ID)).isEqualTo(new PersonaSnapshot(2L, "우리 아빠"));
    }

    @Test
    void 선택이_없으면_기본_페르소나를_돌려준다() {
        when(personaRepository.findById(1L)).thenReturn(Optional.of(minji));

        assertThat(reader.findPersonaFor(USER_ID)).isEqualTo(new PersonaSnapshot(1L, "민지"));
    }

    @Test
    void 통화에_저장한_페르소나의_설정을_바꾼_이름으로_돌려준다() {
        when(personaRepository.findById(2L)).thenReturn(Optional.of(dad));
        when(nameRepository.findByUser_IdAndPersona_Id(USER_ID, 2L))
                .thenReturn(Optional.of(new PersonaName(user, dad, "우리 아빠")));

        assertThat(reader.findProfile(USER_ID, 2L)).isEqualTo(new PersonaProfile(2L, "우리 아빠", "문구", "ash"));
    }

    @Test
    void 기본_페르소나가_없으면_PERSONA_NOT_FOUND() {
        assertThatThrownBy(() -> reader.findPersonaFor(USER_ID))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(PersonaException.PERSONA_NOT_FOUND));
    }
}
