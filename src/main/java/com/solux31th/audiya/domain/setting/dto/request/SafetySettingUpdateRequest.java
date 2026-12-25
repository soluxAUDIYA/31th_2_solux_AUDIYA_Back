package com.solux31th.audiya.domain.setting.dto.request;

import jakarta.validation.constraints.*;

public record SafetySettingUpdateRequest(
  @NotBlank @Size(min = 2, max = 30) String sosMessage,
  @NotBlank @Size(min = 2, max = 30) String safeMessage,
  @NotNull @Min(0) @Max(100) Integer screamSensitivity,
  @NotNull @Min(0) @Max(100) Integer anomalySensitivity
) {
  public SafetySettingUpdateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
