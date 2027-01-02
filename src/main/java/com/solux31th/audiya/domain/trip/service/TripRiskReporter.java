package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.service.RiskEventService;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// Trip에서 판정한 경로 이탈·장시간 정지를 emergency 도메인에 전달한다.
// RiskEventService.receive는 진행 중인 트랜잭션 안에서 부르면 거절하므로, 위치 저장이 커밋된 뒤에 호출해야 한다
@Slf4j
@Component
@RequiredArgsConstructor
public class TripRiskReporter {

    private final RiskEventService riskEventService;

    // 전달에 실패해도 위치 저장 응답은 그대로 돌려준다. 실패는 로그로 남긴다.
    // 반환값: 다시 시도할 만한 실패인지. 요청이 잘못됐거나(검증 실패) 귀가를 찾을 수 없으면 다시 보내도 같으므로 false.
    // 저장 실패(RISK_EVENT_UNAVAILABLE)와 자동 SOS 신규 접수 중단(AUTO_SOS_UNAVAILABLE)은 일시적이라 다시 판정·전달한다
    public boolean report(TripRiskEvent event) {
        try {
            riskEventService.receive(event.tripId(), new RiskEventRequest(
                    event.eventId(), event.type().name(), event.reason(), event.occurredAt()));
            return false;
        } catch (BusinessException e) {
            boolean retry = e.getErrorCode() == EmergencyErrorCode.RISK_EVENT_UNAVAILABLE
                    || e.getErrorCode() == EmergencyErrorCode.AUTO_SOS_UNAVAILABLE;
            log.warn("위험 이벤트 전달 실패 tripId={} eventId={} code={} retry={}",
                    event.tripId(), event.eventId(), e.getErrorCode(), retry);
            return retry;
        } catch (RuntimeException e) {
            log.warn("위험 이벤트 전달 실패 tripId={} eventId={} retry=true", event.tripId(), event.eventId(), e);
            return true;
        }
    }
}
