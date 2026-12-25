package com.solux31th.audiya.domain.setting.dto.request;

import jakarta.validation.constraints.*;

public record SafetySettingUpdateRequest(
  @NotBlank(message = "SOS 문구는 필수입니다.")
  @Size(min = 2, max = 30) 
  @Pattern(
    regexp = "^[가-힣]+(?: [가-힣]+)*$",
    message = "한글만 입력하고, 단어 사이는 공백 한 칸으로 구분해 주세요."
  )
  String sosMessage,

  @NotBlank(message = "SAFE 문구는 필수입니다.")
  @Size(min = 2, max = 30) 
  @Pattern(
    regexp = "^[가-힣]+(?: [가-힣]+)*$",
    message = "한글만 입력하고, 단어 사이는 공백 한 칸으로 구분해 주세요."
  )
  String safeMessage,
  
  @NotNull @Min(0) @Max(100) Integer screamSensitivity,
  @NotNull @Min(0) @Max(100) Integer anomalySensitivity
) {
  public SafetySettingUpdateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
