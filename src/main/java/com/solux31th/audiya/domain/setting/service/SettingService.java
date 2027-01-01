package com.solux31th.audiya.domain.setting.service;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.setting.dto.request.*;
import com.solux31th.audiya.domain.setting.dto.response.*;
import com.solux31th.audiya.domain.setting.entity.SafetySetting;
import com.solux31th.audiya.domain.setting.exception.SettingException;
import com.solux31th.audiya.domain.setting.repository.SafetySettingRepository;
import com.solux31th.audiya.domain.setting.validation.SafetyPhraseValidator;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingService {
  // 임시 기본값
  private static final int DEFAULT_SENSITIVITY = 50;
  private final UserRepository userRepository;
  private final SafetySettingRepository settingRepository;
  private final SafetyPhraseValidator phraseValidator;
  private final EntityManager entityManager;

  @Transactional
  public SafetySettingCreateResponse create(Long userId, SafetySettingCreateRequest request) {
    requireUserId(userId);

    User user = entityManager.find(User.class, userId, LockModeType.PESSIMISTIC_WRITE);
    if (user == null || user.getDeletedAt() != null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
    if (settingRepository.existsByUser_Id(userId)) {
      throw new BusinessException(SettingException.SAFETY_SETTING_ALREADY_EXISTS);
    }
    phraseValidator.validate(request.sosMessage(), request.safeMessage());
    SafetySetting setting = settingRepository.save(new SafetySetting(user,
      request.sosMessage(), request.safeMessage(), DEFAULT_SENSITIVITY, DEFAULT_SENSITIVITY));
    // 문구 저장과 온보딩 완료를 같은 트랜잭션에서 반영한다. 실패하면 함께 롤백된다.
    user.completeOnboarding();
    return new SafetySettingCreateResponse(setting.getId(), setting.isCompleted());
  }

  public SafetySettingResponse get(Long userId) {
    findUser(userId);
    return SafetySettingResponse.from(findSetting(userId));
  }

  @Transactional
  public SafetySettingUpdateResponse update(Long userId, SafetySettingUpdateRequest request) {
    findUser(userId);
    SafetySetting setting = findSetting(userId);
    phraseValidator.validate(request.sosMessage(), request.safeMessage());
    setting.update(request.sosMessage(), request.safeMessage(),
      request.screamSensitivity(), request.anomalySensitivity());
    // updatedAt이 반영된 뒤 응답을 만듦
    settingRepository.flush();
    return new SafetySettingUpdateResponse(setting.getId(), setting.isCompleted(),
      setting.getUpdatedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime());
  }

  private void requireUserId(Long userId) {
    if (userId == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }

  private User findUser(Long userId) {
    requireUserId(userId);
    return userRepository.findById(userId)
      .filter(user -> user.getDeletedAt() == null)
      .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
  }

  private SafetySetting findSetting(Long userId) {
    return settingRepository.findByUser_Id(userId)
      .orElseThrow(() -> new BusinessException(SettingException.SAFETY_SETTING_NOT_FOUND));
  }
}
