package com.solux31th.audiya.domain.setting.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SafetySettingCreateRequest(
  @NotBlank @Size(min = 2, max = 30) String sosMessage,
  @NotBlank @Size(min = 2, max = 30) String safeMessage
) {
  public SafetySettingCreateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
