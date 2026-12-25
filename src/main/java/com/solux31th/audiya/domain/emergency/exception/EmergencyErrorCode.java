package com.solux31th.audiya.domain.emergency.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum EmergencyErrorCode implements ErrorCode {
    INVALID_IDEMPOTENCY_KEY(HttpStatus.BAD_REQUEST, "Idempotency-Key에 UUID가 필요합니다."),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "다른 귀가에 사용한 요청 키입니다."),
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "귀가 정보를 찾을 수 없습니다."),
    TRIP_NOT_ACTIVE(HttpStatus.CONFLICT, "귀가 준비 중이거나 진행 중인 경우에만 SOS를 요청할 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
