package com.solux31th.audiya.domain.setting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.solux31th.audiya.domain.setting.entity.SafetySetting;

public record SafetySettingResponse(
  @JsonProperty("safety_setting_id") Long safetySettingId,
  @JsonProperty("sos_message") String sosMessage,
  @JsonProperty("safe_message") String safeMessage,
  @JsonProperty("scream_sensitivity") int screamSensitivity,
  @JsonProperty("anomaly_sensitivity") int anomalySensitivity,
  @JsonProperty("is_completed") boolean completed
) {
  public static SafetySettingResponse from(SafetySetting setting) {
    return new SafetySettingResponse(setting.getId(), setting.getSosMessage(),
      setting.getSafeMessage(), setting.getScreamSensitivity(),
      setting.getAnomalySensitivity(), setting.isCompleted());
  }
}
