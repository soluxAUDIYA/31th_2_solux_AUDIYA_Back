package com.solux31th.audiya.domain.setting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SafetySettingCreateResponse(
  @JsonProperty("safety_setting_id") Long safetySettingId,
  @JsonProperty("is_completed") boolean completed
) {}
