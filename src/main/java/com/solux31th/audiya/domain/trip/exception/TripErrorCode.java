package com.solux31th.audiya.domain.trip.exception;

import com.solux31th.audiya.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

// trip 도메인 오류 코드
@Getter
@RequiredArgsConstructor
public enum TripErrorCode implements ErrorCode {

    TRIP_ALREADY_IN_PROGRESS(HttpStatus.CONFLICT, "이미 진행 중인 귀가가 있습니다."),
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 귀가입니다."),
    TRIP_ACCESS_DENIED(HttpStatus.FORBIDDEN, "본인의 귀가가 아닙니다."),
    TRIP_NOT_READY(HttpStatus.BAD_REQUEST, "시작 전(READY) 상태의 귀가가 아닙니다."),
    TRIP_NOT_IN_PROGRESS(HttpStatus.BAD_REQUEST, "진행 중인 귀가가 아닙니다."),
    TRIP_ALREADY_ENDED(HttpStatus.BAD_REQUEST, "이미 종료된 귀가입니다."),
    ROUTE_NOT_SELECTED(HttpStatus.BAD_REQUEST, "경로를 선택한 뒤 귀가를 시작할 수 있습니다."),
    LOCATION_TIME_IN_FUTURE(HttpStatus.BAD_REQUEST, "위치 기록 시각이 서버 시각보다 너무 늦습니다. 기기 시계를 확인해 주세요."),
    TRIP_REPORT_NOT_FOUND(HttpStatus.NOT_FOUND, "귀가 리포트가 없습니다. 도착 처리된 귀가만 리포트가 있습니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}
