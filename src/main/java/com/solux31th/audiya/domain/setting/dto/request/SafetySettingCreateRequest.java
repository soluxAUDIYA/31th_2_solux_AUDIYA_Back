package com.solux31th.audiya.domain.setting.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SafetySettingCreateRequest(
  @JsonProperty("sos_message") @NotBlank @Size(min = 2, max = 30) String sosMessage,
  @JsonProperty("safe_message") @NotBlank @Size(min = 2, max = 30) String safeMessage
) {
  public SafetySettingCreateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
