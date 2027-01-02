package com.solux31th.audiya.domain.aicall.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// aicall 도메인 오류 코드
@Getter
@RequiredArgsConstructor
public enum AiCallErrorCode implements ErrorCode {

    // 남의 귀가도 TRIP_NOT_FOUND로 응답해서 귀가가 존재하는지 드러내지 않는다
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "귀가 정보를 찾을 수 없습니다."),
    TRIP_NOT_IN_PROGRESS(HttpStatus.CONFLICT, "진행 중인 귀가가 아닙니다."),
    AI_CALL_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "이번 달 AI 통화 사용 한도를 초과했습니다."),
    AI_CALL_NOT_FOUND(HttpStatus.NOT_FOUND, "AI 통화 정보를 찾을 수 없습니다."),
    AI_CALL_NOT_CONNECTED(HttpStatus.CONFLICT, "이미 종료된 AI 통화입니다."),
    AI_DETECTION_CONFLICT(HttpStatus.CONFLICT, "다른 감지에 사용한 eventId입니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
