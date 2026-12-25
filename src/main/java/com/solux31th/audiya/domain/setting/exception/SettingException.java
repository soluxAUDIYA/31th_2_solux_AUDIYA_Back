package com.solux31th.audiya.domain.setting.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum SettingException implements ErrorCode {
  SAFETY_SETTING_NOT_FOUND(HttpStatus.NOT_FOUND, "안전 설정이 등록되지 않았습니다."),
  SAFETY_SETTING_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 안전 설정이 등록되어 있습니다."),
  INVALID_SAFETY_PHRASE("안전 문구에는 글자 또는 숫자가 포함되어야 합니다."),
  SIMILAR_SAFETY_PHRASES("응급 문구와 안전 확인 문구가 너무 유사합니다. 발음이 뚜렷하게 다른 문구를 입력해 주세요.");

  private final String message;
  private final HttpStatus status;

  SettingException(String message) {
    this(HttpStatus.BAD_REQUEST, message);
  }

  SettingException(HttpStatus status, String message) {
    this.status = status;
    this.message = message;
  }

  @Override
  public String getCode() {
    return name();
  }

  @Override
  public HttpStatus getStatus() {
    return status;
  }

  @Override
  public String getMessage() {
    return message;
  }
}
