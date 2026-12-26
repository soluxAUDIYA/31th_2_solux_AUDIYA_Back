package com.solux31th.audiya.domain.aicall.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// AI 통화 종료 요청. 앱은 USER_END와 DISCONNECTED만 보낼 수 있다 (나머지 사유는 서버가 정한다)
// enum으로 받으면 잘못된 값이 fieldErrors 없이 MALFORMED_REQUEST가 되므로 문자열로 받아 검증한다
public record AiCallEndRequest(
        @NotNull(message = "END_REASON_REQUIRED")
        @Pattern(regexp = "^(USER_END|DISCONNECTED)$", message = "END_REASON_INVALID")
        String reason
) {
}
