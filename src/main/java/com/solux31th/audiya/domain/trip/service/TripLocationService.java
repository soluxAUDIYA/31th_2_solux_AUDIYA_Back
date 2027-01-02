package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.trip.dto.request.TripLocationRequest;
import com.solux31th.audiya.domain.trip.dto.response.TripLocationResponse;
import com.solux31th.audiya.domain.trip.event.TripRiskEvent;
import com.solux31th.audiya.domain.trip.service.TripTrackingService.TrackingResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

// 위치 전송 API의 입구. 트랜잭션을 걸지 않는다.
// 1) TripTrackingService가 한 트랜잭션에서 위치 저장·판정을 끝내고 커밋
// 2) 그 뒤에 판정된 위험을 TripRiskReporter로 emergency에 전달
// 3) 일시적인 이유로 전달에 실패하면 그 판정을 '아직 안 보냄'으로 되돌려, 다음 위치에서 다시 판정·전달되게 한다
@Service
@RequiredArgsConstructor
public class TripLocationService {

    private final TripTrackingService tripTrackingService;
    private final TripRiskReporter tripRiskReporter;

    public TripLocationResponse recordLocation(Long userId, Long tripId, TripLocationRequest request) {
        TrackingResult result = tripTrackingService.recordLocation(userId, tripId, request);
        for (TripRiskEvent risk : result.risks()) {
            if (tripRiskReporter.report(risk)) {
                tripTrackingService.markUndelivered(userId, tripId, risk.type());
            }
        }
        return result.response();
    }
}
