package com.solux31th.audiya.domain.persona.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

public enum PersonaException implements ErrorCode {
  PERSONA_NOT_FOUND;

  public String getCode() { return name(); }
  public HttpStatus getStatus() { return HttpStatus.NOT_FOUND; }
  public String getMessage() { return "존재하지 않는 페르소나입니다."; }
}
