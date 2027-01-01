package com.solux31th.audiya.domain.contact.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record ContactCreateRequest(
  @NotBlank
  @Size(max = 50)
  String name,

  @NotBlank(message = "전화번호는 필수 입력 항목입니다.")
  @Pattern(
    regexp = "^01[016789][0-9]{7,8}$",
    message = "전화번호는 하이픈 없이 올바른 휴대전화 번호로 입력해 주세요."
  )
  String phoneNumber,

  @NotBlank(message = "비상연락처 전화번호 인증을 완료해 주세요.")
  String verificationToken
) {}
