package com.solux31th.audiya.domain.setting.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

public record SafetySettingUpdateRequest(
  @JsonProperty("sos_message") @NotBlank @Size(min = 2, max = 30) String sosMessage,
  @JsonProperty("safe_message") @NotBlank @Size(min = 2, max = 30) String safeMessage,
  @JsonProperty("scream_sensitivity") @NotNull @Min(0) @Max(100) Integer screamSensitivity,
  @JsonProperty("anomaly_sensitivity") @NotNull @Min(0) @Max(100) Integer anomalySensitivity
) {
  public SafetySettingUpdateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
