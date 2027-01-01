package com.solux31th.audiya.domain.persona.service;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.persona.dto.response.*;
import com.solux31th.audiya.domain.persona.entity.*;
import com.solux31th.audiya.domain.persona.exception.PersonaException;
import com.solux31th.audiya.domain.persona.repository.*;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PersonaService {
  private static final Long DEFAULT_PERSONA_ID = 1L;
  private final AiPersonaRepository personaRepository;
  private final AiSettingRepository settingRepository;
  private final PersonaNameRepository nameRepository;
  private final UserRepository userRepository;
  private final EntityManager entityManager;

  public PersonaListResponse getPersonas(Long userId) {
    findUser(userId, false);
    Map<Long, String> names = nameRepository.findAllByUser_Id(userId).stream()
      .collect(Collectors.toMap(entry -> entry.getPersona().getId(), PersonaName::getName));
    return new PersonaListResponse(personaRepository.findAllByOrderByIdAsc().stream()
      .map(persona -> new AiPersonaResponse(persona.getId(), persona.getDefaultName(),
        names.getOrDefault(persona.getId(), persona.getDefaultName()),
        persona.getDescription(), persona.getIntroLine(), persona.getImageUrl(), persona.getVoice()))
      .toList());
  }

  public AiSettingResponse getSelectedPersona(Long userId) {
    findUser(userId, false);
    // 저장된 선택이 없으면 기본 민지를 적용
    AiPersona persona = settingRepository.findByUser_Id(userId)
      .map(AiSetting::getPersona).orElseGet(() -> findPersona(DEFAULT_PERSONA_ID));
    return new AiSettingResponse(persona.getId(), resolveName(userId, persona),
      persona.getDescription(), persona.getIntroLine(), persona.getImageUrl(), persona.getVoice());
  }

  @Transactional
  public PersonaNameResponse updateName(Long userId, Long personaId, String name) {
    User user = findUser(userId, true);
    AiPersona persona = findPersona(personaId);
    PersonaName entry = nameRepository.findByUser_IdAndPersona_Id(userId, personaId)
      .orElseGet(() -> nameRepository.save(new PersonaName(user, persona, name)));
    entry.rename(name);
    return new PersonaNameResponse(persona.getId(), entry.getName());
  }

  @Transactional
  public PersonaSelectionResponse selectPersona(Long userId, Long personaId) {
    User user = findUser(userId, true);
    AiPersona persona = findPersona(personaId);
    AiSetting setting = settingRepository.findByUser_Id(userId)
      .orElseGet(() -> settingRepository.save(new AiSetting(user, persona)));
    setting.select(persona);
    return new PersonaSelectionResponse(
      persona.getId(), resolveName(userId, persona), true, persona.getVoice());
  }

  private String resolveName(Long userId, AiPersona persona) {
    return nameRepository.findByUser_IdAndPersona_Id(userId, persona.getId())
      .map(PersonaName::getName).orElse(persona.getDefaultName());
  }

  private AiPersona findPersona(Long personaId) {
    return personaRepository.findById(personaId)
      .orElseThrow(() -> new BusinessException(PersonaException.PERSONA_NOT_FOUND));
  }

  private User findUser(Long userId, boolean lock) {
    if (userId == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    // 같은 사용자의 최초 이름 저장 및 선택을 직렬화
    User user = lock ? entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE)
      : userRepository.findById(userId).orElse(null);
    if (user == null || user.getDeletedAt() != null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    return user;
  }
}
