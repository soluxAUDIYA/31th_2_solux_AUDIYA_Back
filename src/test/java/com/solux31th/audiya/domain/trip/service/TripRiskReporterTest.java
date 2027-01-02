package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.service.RiskEventService;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.domain.trip.event.TripRiskType;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TripRiskReporterTest {

    @Mock
    private RiskEventService riskEventService;

    @InjectMocks
    private TripRiskReporter reporter;

    private final TripRiskEvent event = new TripRiskEvent(10L, 1L, TripRiskType.OFF_ROUTE,
            "경로에서 72m 벗어남 (연속 2회)", new BigDecimal("37.5481"), new BigDecimal("126.9648"),
            Instant.parse("2026-12-29T12:00:45Z"), "OFF_ROUTE:10:1798545645");

    @Test
    @DisplayName("TripRiskEvent를 RiskEventRequest로 옮겨 RiskEventService에 전달한다")
    void mapsToRiskEventRequest() {
        boolean retry = reporter.report(event);

        assertThat(retry).isFalse();
        ArgumentCaptor<RiskEventRequest> captor = ArgumentCaptor.forClass(RiskEventRequest.class);
        verify(riskEventService).receive(eq(10L), captor.capture());
        assertThat(captor.getValue().eventId()).isEqualTo("OFF_ROUTE:10:1798545645");
        assertThat(captor.getValue().type()).isEqualTo("OFF_ROUTE");
        assertThat(captor.getValue().reason()).isEqualTo("경로에서 72m 벗어남 (연속 2회)");
        assertThat(captor.getValue().occurredAt()).isEqualTo(Instant.parse("2026-12-29T12:00:45Z"));
    }

    @Test
    @DisplayName("요청이 잘못된 실패(검증 실패)는 예외를 던지지 않고, 다시 보내도 같으므로 재시도하지 않는다")
    void validationFailureNotRetried() {
        given(riskEventService.receive(eq(10L), any()))
                .willThrow(new BusinessException(CommonErrorCode.VALIDATION_FAILED));

        assertThat(reporter.report(event)).isFalse();
    }

    @Test
    @DisplayName("위험 이벤트를 저장하지 못한 일시적 실패는 재시도 대상이다")
    void unavailableIsRetried() {
        given(riskEventService.receive(eq(10L), any()))
                .willThrow(new BusinessException(EmergencyErrorCode.RISK_EVENT_UNAVAILABLE));

        assertThat(reporter.report(event)).isTrue();
    }

    @Test
    @DisplayName("자동 SOS 신규 접수를 잠시 못 받는 실패도 재시도 대상이다")
    void autoSosUnavailableIsRetried() {
        given(riskEventService.receive(eq(10L), any()))
                .willThrow(new BusinessException(EmergencyErrorCode.AUTO_SOS_UNAVAILABLE));

        assertThat(reporter.report(event)).isTrue();
    }

    @Test
    @DisplayName("예상하지 못한 예외도 밖으로 던지지 않고 재시도 대상으로 본다")
    void unexpectedExceptionIsRetried() {
        given(riskEventService.receive(eq(10L), any())).willThrow(new IllegalStateException("DB 연결 끊김"));

        assertThatCode(() -> assertThat(reporter.report(event)).isTrue()).doesNotThrowAnyException();
    }
}
