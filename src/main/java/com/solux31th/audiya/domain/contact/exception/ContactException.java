package com.solux31th.audiya.domain.contact.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ContactException implements ErrorCode {

  CONTACT_NOT_FOUND(
    HttpStatus.NOT_FOUND,
    "비상연락처를 찾을 수 없습니다."
  ),
  CONTACT_LIMIT_EXCEEDED(
    HttpStatus.BAD_REQUEST,
    "비상연락처는 최대 10개까지 등록할 수 있습니다."
  ),
  CONTACT_PHONE_DUPLICATED(
    HttpStatus.CONFLICT,
    "이미 등록된 전화번호입니다."
  ),
  INVALID_CONTACT_PRIORITY(
    HttpStatus.BAD_REQUEST,
    "현재 비상연락처 개수 범위 안의 우선순위를 지정해주세요."
  ),
  CONTACT_CODE_EXPIRED(
    HttpStatus.BAD_REQUEST,
    "인증번호가 만료되었습니다. 다시 요청해 주세요."
  ),
  CONTACT_CODE_MISMATCH(
    HttpStatus.BAD_REQUEST,
    "인증번호가 일치하지 않습니다."
  ),
  CONTACT_CODE_ATTEMPTS_EXCEEDED(
    HttpStatus.TOO_MANY_REQUESTS,
    "인증번호 입력 횟수를 초과했습니다. 다시 요청해 주세요."
  ),
  CONTACT_SMS_RESEND_TOO_SOON(
    HttpStatus.TOO_MANY_REQUESTS,
    "잠시 후 인증번호를 다시 요청해 주세요."
  ),
  CONTACT_SMS_SEND_FAILED(
    HttpStatus.BAD_GATEWAY,
    "인증 문자를 발송하지 못했습니다."
  ),
  CONTACT_VERIFICATION_REQUIRED(
    HttpStatus.BAD_REQUEST,
    "비상연락처 전화번호 인증을 완료해 주세요."
  ),
  CONTACT_VERIFICATION_INVALID(
    HttpStatus.BAD_REQUEST,
    "비상연락처 인증 정보가 유효하지 않습니다. 다시 인증해 주세요."
  );

  private final HttpStatus status;
  private final String message;

  @Override
  public String getCode() {
    return name();
  }
}
