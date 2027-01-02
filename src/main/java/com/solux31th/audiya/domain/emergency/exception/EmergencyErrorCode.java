package com.solux31th.audiya.domain.emergency.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum EmergencyErrorCode implements ErrorCode {
    AUTO_SOS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "자동 SOS 신규 접수를 사용할 수 없습니다."),
    INVALID_IDEMPOTENCY_KEY(HttpStatus.BAD_REQUEST, "Idempotency-Key에 UUID가 필요합니다."),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "다른 요청에 사용한 키입니다."),
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "귀가 정보를 찾을 수 없습니다."),
    RISK_EVENT_CONFLICT(HttpStatus.CONFLICT, "같은 이벤트 ID로 다른 내용이 접수되었습니다."),
    RISK_EVENT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "위험 이벤트를 저장할 수 없습니다."),
    ARRIVAL_CONFLICT(HttpStatus.CONFLICT, "귀가 완료 상태 또는 도착 정보가 일치하지 않습니다."),
    ARRIVAL_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "도착 알림 요청을 접수할 수 없습니다."),
    TRIP_NOT_ACTIVE(HttpStatus.CONFLICT, "귀가 준비 중이거나 진행 중인 경우에만 SOS를 요청할 수 있습니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
