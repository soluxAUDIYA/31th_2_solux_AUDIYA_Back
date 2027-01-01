package com.solux31th.audiya.domain.route.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// route 도메인 오류 코드
@Getter
@RequiredArgsConstructor
public enum RouteErrorCode implements ErrorCode {

    MAP_API_ERROR(HttpStatus.BAD_GATEWAY, "지도 API 호출에 실패했습니다. 잠시 후 다시 시도해 주세요."),
    SEARCH_HISTORY_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 검색 기록입니다."),
    SEARCH_HISTORY_ACCESS_DENIED(HttpStatus.FORBIDDEN, "본인의 검색 기록이 아닙니다."),
    USER_PLACE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 저장 장소입니다."),
    USER_PLACE_ACCESS_DENIED(HttpStatus.FORBIDDEN, "본인의 저장 장소가 아닙니다."),
    INVALID_PLACE_NAME(HttpStatus.BAD_REQUEST, "장소 이름을 입력해 주세요."),
    USER_PLACE_TYPE_DUPLICATED(HttpStatus.CONFLICT, "집과 회사는 하나씩만 저장할 수 있습니다."),
    ROUTE_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 경로입니다."),
    ROUTE_NOT_IN_TRIP(HttpStatus.BAD_REQUEST, "해당 귀가의 경로가 아닙니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
