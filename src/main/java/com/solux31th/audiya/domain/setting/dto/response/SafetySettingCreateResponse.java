package com.solux31th.audiya.domain.setting.dto.response;

public record SafetySettingCreateResponse(
  Long safetySettingId,
  boolean isCompleted
) {}
