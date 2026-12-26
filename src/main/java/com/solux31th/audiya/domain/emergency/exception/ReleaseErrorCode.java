package com.solux31th.audiya.domain.emergency.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ReleaseErrorCode implements ErrorCode {
    RELEASE_CONFLICT(HttpStatus.CONFLICT, "현재 해제 가능한 사건이 아닙니다."),
    VERSION_CONFLICT(HttpStatus.CONFLICT, "사건 상태가 변경되었습니다."),
    DEADLINE_PASSED(HttpStatus.CONFLICT, "안전 확인 시간이 지났습니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
