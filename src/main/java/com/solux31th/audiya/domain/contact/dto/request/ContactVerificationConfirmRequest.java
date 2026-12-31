package com.solux31th.audiya.domain.contact.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ContactVerificationConfirmRequest (
  @NotBlank(message = "전화번호는 필수입니다.")
  @Pattern(
    regexp = "^01[016789][0-9]{7,8}$",
    message = "전화번호는 하이픈 없이 올바른 휴대전화 번호로 입력해 주세요."
  )
  String phoneNumber,

  @NotBlank(message = "인증번호는 필수입니다.")
  @Pattern(
    regexp = "^[0-9]{6}$",
    message = "인증번호는 숫자 6자리로 입력해 주세요."
  )
  String code
) {}