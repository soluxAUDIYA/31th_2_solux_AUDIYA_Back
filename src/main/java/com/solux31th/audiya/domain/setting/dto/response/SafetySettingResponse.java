package com.solux31th.audiya.domain.setting.dto.response;

import com.solux31th.audiya.domain.setting.entity.SafetySetting;

public record SafetySettingResponse(
  Long safetySettingId,
  String sosMessage,
  String safeMessage,
  int screamSensitivity,
  int anomalySensitivity,
  boolean isCompleted
) {
  public static SafetySettingResponse from(SafetySetting setting) {
    return new SafetySettingResponse(setting.getId(), setting.getSosMessage(),
      setting.getSafeMessage(), setting.getScreamSensitivity(),
      setting.getAnomalySensitivity(), setting.isCompleted());
  }
}
