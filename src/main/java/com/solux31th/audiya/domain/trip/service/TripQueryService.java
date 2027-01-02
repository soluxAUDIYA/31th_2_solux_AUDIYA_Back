package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.trip.dto.response.TripReportResponse;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.repository.TripLocationRepository;
import com.solux31th.audiya.domain.trip.repository.TripReportRepository;
import com.solux31th.audiya.domain.trip.tracking.TripTrackingStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Optional;

// 다른 도메인(emergency, guardian)에 Trip 정보를 제공하는 조회 전용 서비스.
// 같은 서버 안이라 HTTP API 대신 이 메서드를 호출한다. 권한 확인은 호출하는 쪽에서 한다.
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripQueryService {

    private final TripTrackingStore trackingStore;
    private final TripLocationRepository tripLocationRepository;
    private final TripReportRepository tripReportRepository;

    // 최신 위치: Redis의 판정 위치를 우선 쓰고, 없으면 DB에 기록된 마지막 위치
    public Optional<LatestLocation> getLatestLocation(Long tripId) {
        Optional<LatestLocation> tracked = trackingStore.find(tripId)
                .filter(state -> state.hasLastLocation())
                .map(state -> new LatestLocation(tripId, decimal(state.lastLat()), decimal(state.lastLng()),
                        state.lastRecordedAt()));
        if (tracked.isPresent()) {
            return tracked;
        }
        return tripLocationRepository.findFirstByTripIdOrderByRecordedAtDescIdDesc(tripId)
                .map(location -> new LatestLocation(tripId, location.getLatitude(), location.getLongitude(),
                        location.getRecordedAt()));
    }

    // 귀가 리포트 (도착 처리 전이면 empty). 보호자 리포트 화면 등에 사용
    public Optional<TripReportResponse> getReport(Long tripId) {
        return tripReportRepository.findByTripId(tripId).map(TripReportResponse::from);
    }

    // 보호자 도착 알림을 보낸 뒤 호출한다
    @Transactional
    public void markArrivalNotified(Long tripId) {
        tripReportRepository.findByTripId(tripId).ifPresent(TripReport::markArrivalNotified);
    }

    public record LatestLocation(Long tripId, BigDecimal latitude, BigDecimal longitude, LocalDateTime recordedAt) {
    }

    private static BigDecimal decimal(Double value) {
        return BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }
}
