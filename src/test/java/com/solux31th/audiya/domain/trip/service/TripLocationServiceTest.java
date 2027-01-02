package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.trip.dto.request.TripLocationRequest;
import com.solux31th.audiya.domain.trip.dto.response.TripLocationResponse;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.domain.trip.event.TripRiskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TripLocationServiceTest {

    @Mock
    private TripTrackingService tripTrackingService;
    @Mock
    private TripRiskReporter tripRiskReporter;

    @InjectMocks
    private TripLocationService tripLocationService;

    private final TripLocationRequest request = new TripLocationRequest(
            new BigDecimal("37.5481"), new BigDecimal("126.9648"), 5f, LocalDateTime.of(2026, 12, 29, 21, 0, 45));

    @Test
    @DisplayName("위치 저장(트랜잭션)이 끝난 뒤, 판정된 위험을 하나씩 전달하고 저장 결과를 돌려준다")
    void reportsRisksAfterRecording() {
        TripRiskEvent offRoute = risk(TripRiskType.OFF_ROUTE);
        TripRiskEvent stopped = risk(TripRiskType.STOPPED);
        TripLocationResponse response = new TripLocationResponse(300, 270, true);
        given(tripTrackingService.recordLocation(1L, 10L, request))
                .willReturn(new TripTrackingService.TrackingResult(response, List.of(offRoute, stopped)));

        TripLocationResponse result = tripLocationService.recordLocation(1L, 10L, request);

        assertThat(result).isEqualTo(response);
        InOrder order = inOrder(tripTrackingService, tripRiskReporter);
        order.verify(tripTrackingService).recordLocation(1L, 10L, request);
        order.verify(tripRiskReporter).report(offRoute);
        order.verify(tripRiskReporter).report(stopped);
    }

    @Test
    @DisplayName("판정된 위험이 없으면 전달하지 않는다")
    void noRisks() {
        given(tripTrackingService.recordLocation(1L, 10L, request)).willReturn(
                new TripTrackingService.TrackingResult(new TripLocationResponse(300, 270, false), List.of()));

        tripLocationService.recordLocation(1L, 10L, request);

        verify(tripRiskReporter, never()).report(any());
    }

    @Test
    @DisplayName("일시적으로 전달에 실패한 위험만 '아직 안 보냄'으로 되돌려 다음 위치에서 다시 판정되게 한다")
    void markUndeliveredOnRetryableFailure() {
        TripRiskEvent offRoute = risk(TripRiskType.OFF_ROUTE);
        TripRiskEvent stopped = risk(TripRiskType.STOPPED);
        given(tripTrackingService.recordLocation(1L, 10L, request)).willReturn(new TripTrackingService.TrackingResult(
                new TripLocationResponse(300, 270, true), List.of(offRoute, stopped)));
        given(tripRiskReporter.report(offRoute)).willReturn(true);
        given(tripRiskReporter.report(stopped)).willReturn(false);

        tripLocationService.recordLocation(1L, 10L, request);

        verify(tripTrackingService).markUndelivered(1L, 10L, TripRiskType.OFF_ROUTE);
        verify(tripTrackingService, never()).markUndelivered(1L, 10L, TripRiskType.STOPPED);
    }

    @Test
    @DisplayName("미전달 표시가 실패해도 위치 응답을 돌려주고 나머지 위험 전달을 계속한다")
    void markUndeliveredFailureIsolated() {
        TripRiskEvent offRoute = risk(TripRiskType.OFF_ROUTE);
        TripRiskEvent stopped = risk(TripRiskType.STOPPED);
        TripLocationResponse response = new TripLocationResponse(300, 270, true);
        given(tripTrackingService.recordLocation(1L, 10L, request))
                .willReturn(new TripTrackingService.TrackingResult(response, List.of(offRoute, stopped)));
        given(tripRiskReporter.report(offRoute)).willReturn(true);
        willThrow(new IllegalStateException("DB 잠금 실패"))
                .given(tripTrackingService).markUndelivered(1L, 10L, TripRiskType.OFF_ROUTE);

        TripLocationResponse result = tripLocationService.recordLocation(1L, 10L, request);

        assertThat(result).isEqualTo(response);
        verify(tripRiskReporter).report(stopped);
    }

    private TripRiskEvent risk(TripRiskType type) {
        return new TripRiskEvent(10L, 1L, type, "사유", new BigDecimal("37.5481"), new BigDecimal("126.9648"),
                Instant.parse("2026-12-29T12:00:45Z"), type.name() + ":10:1798545645");
    }
}
