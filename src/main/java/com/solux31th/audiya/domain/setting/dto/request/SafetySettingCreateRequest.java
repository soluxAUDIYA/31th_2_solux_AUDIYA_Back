package com.solux31th.audiya.domain.setting.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record SafetySettingCreateRequest(
  // 문구 입력 기준 추후 수정 
  // 한글 2~30자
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
  String safeMessage
) {
  public SafetySettingCreateRequest {
    sosMessage = sosMessage == null ? null : sosMessage.strip();
    safeMessage = safeMessage == null ? null : safeMessage.strip();
  }
}
