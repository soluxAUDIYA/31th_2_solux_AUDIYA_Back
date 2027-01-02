package com.solux31th.audiya.domain.trip.service;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import com.solux31th.audiya.domain.aicall.service.AiCallService;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.dto.request.TripCreateRequest;
import com.solux31th.audiya.domain.trip.dto.request.TripEndRequest;
import com.solux31th.audiya.domain.trip.dto.response.CurrentTripResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripCreateResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripDetailResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripEndResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripListResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripReportResponse;
import com.solux31th.audiya.domain.trip.dto.response.TripStartResponse;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripEndType;
import com.solux31th.audiya.domain.trip.entity.TripReport;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.event.TripArrivedEvent;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.repository.TripReportRepository;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TripService {

    // 진행 중으로 보는 상태. 사용자당 이 상태의 귀가는 1건만 허용한다.
    private static final List<TripStatus> ACTIVE_STATUSES = List.of(TripStatus.READY, TripStatus.IN_PROGRESS);

    private static final Sort LATEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final TripReportRepository tripReportRepository;
    private final AiCallService aiCallService;
    private final TripReportCalculator tripReportCalculator;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public TripCreateResponse createTrip(Long userId, TripCreateRequest request) {
        if (tripRepository.existsByUserIdAndStatusInAndDeletedAtIsNull(userId, ACTIVE_STATUSES)) {
            throw new BusinessException(TripErrorCode.TRIP_ALREADY_IN_PROGRESS);
        }

        Trip trip = Trip.builder()
                .userId(userId)
                .originName(request.originName())
                .originLat(request.originLat())
                .originLng(request.originLng())
                .destinationName(request.destinationName())
                .destinationLat(request.destinationLat())
                .destinationLng(request.destinationLng())
                .build();

        try {
            // 위 확인을 동시에 통과한 요청은 DB의 UNIQUE 제약(uk_trip_active_user_id)에서 막힌다.
            return TripCreateResponse.from(tripRepository.saveAndFlush(trip));
        } catch (DataIntegrityViolationException e) {
            if (isActiveTripConflict(e)) {
                throw new BusinessException(TripErrorCode.TRIP_ALREADY_IN_PROGRESS);
            }
            throw e;
        }
    }

    // 진행 중인 귀가가 없으면 null
    public CurrentTripResponse getCurrentTrip(Long userId) {
        return tripRepository
                .findFirstByUserIdAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(userId, ACTIVE_STATUSES)
                .map(trip -> CurrentTripResponse.of(trip, findSelectedRouteId(trip.getId())))
                .orElse(null);
    }

    // READY → IN_PROGRESS
    @Transactional
    public TripStartResponse startTrip(Long userId, Long tripId) {
        Trip trip = getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() != TripStatus.READY) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_READY);
        }
        Long routeId = findSelectedRouteId(tripId);
        if (routeId == null) {
            throw new BusinessException(TripErrorCode.ROUTE_NOT_SELECTED);
        }

        trip.start(LocalDateTime.now());
        return TripStartResponse.of(trip, routeId);
    }

    // 도착(COMPLETED)이면 리포트를 만들고, 취소(CANCELLED)면 리포트 없이 종료한다.
    @Transactional
    public TripEndResponse endTrip(Long userId, Long tripId, TripEndRequest request) {
        Trip trip = getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.CANCELLED) {
            throw new BusinessException(TripErrorCode.TRIP_ALREADY_ENDED);
        }

        LocalDateTime now = LocalDateTime.now();
        if (request.endType() == TripEndType.CANCELLED) {
            trip.cancel(now);
            aiCallService.endConnectedSessions(tripId, AiCallEndReason.TRIP_END);
            return TripEndResponse.of(trip, null);
        }

        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_IN_PROGRESS);
        }
        trip.complete(now);
        aiCallService.endConnectedSessions(tripId, AiCallEndReason.TRIP_END);
        TripReport report = tripReportRepository.save(tripReportCalculator.calculate(trip));
        // 보호자 도착 알림은 emergency 도메인이 이 이벤트를 받아 보낸다
        eventPublisher.publishEvent(new TripArrivedEvent(trip.getId(), trip.getUserId(), report.getId(),
                report.getArrivedAt()));
        return TripEndResponse.of(trip, report.getId());
    }

    public TripListResponse getTrips(Long userId, int page, int size) {
        Page<Trip> trips = tripRepository.findByUserIdAndDeletedAtIsNull(userId, PageRequest.of(page, size, LATEST_FIRST));
        List<Long> tripIds = trips.getContent().stream().map(Trip::getId).toList();
        Map<Long, TripReport> reportsByTripId = tripIds.isEmpty()
                ? Map.of()
                : tripReportRepository.findByTripIdIn(tripIds).stream()
                        .collect(Collectors.toMap(TripReport::getTripId, Function.identity()));
        return TripListResponse.of(trips, reportsByTripId);
    }

    public TripReportResponse getReport(Long userId, Long tripId) {
        getOwnedTrip(userId, tripId);
        return tripReportRepository.findByTripId(tripId)
                .map(TripReportResponse::from)
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_REPORT_NOT_FOUND));
    }

    public TripDetailResponse getTrip(Long userId, Long tripId) {
        Trip trip = getOwnedTrip(userId, tripId);
        Route route = routeRepository.findByTripIdAndSelectedTrue(tripId).orElse(null);
        TripReport report = tripReportRepository.findByTripId(tripId).orElse(null);
        return TripDetailResponse.of(trip, route, report);
    }

    // 조회용. 존재하지 않거나 삭제된 귀가는 404, 다른 사용자의 귀가는 403. route 도메인에서도 사용한다
    public Trip getOwnedTrip(Long userId, Long tripId) {
        return checkOwned(tripRepository.findById(tripId), userId);
    }

    // 상태 변경용. 행 잠금을 건 뒤 상태를 확인하므로, 동시에 온 시작·취소·도착 요청 중
    // 먼저 커밋한 요청만 성공하고 뒤 요청은 바뀐 상태를 보고 기존 400 오류로 끝난다.
    public Trip getOwnedTripForUpdate(Long userId, Long tripId) {
        return checkOwned(tripRepository.findByIdForUpdate(tripId), userId);
    }

    private Trip checkOwned(Optional<Trip> found, Long userId) {
        Trip trip = found
                .filter(t -> !t.isDeleted())
                .orElseThrow(() -> new BusinessException(TripErrorCode.TRIP_NOT_FOUND));
        if (!trip.isOwnedBy(userId)) {
            throw new BusinessException(TripErrorCode.TRIP_ACCESS_DENIED);
        }
        return trip;
    }

    private boolean isActiveTripConflict(DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.contains(Trip.ACTIVE_USER_UNIQUE_KEY);
    }

    private Long findSelectedRouteId(Long tripId) {
        return routeRepository.findByTripIdAndSelectedTrue(tripId)
                .map(Route::getId)
                .orElse(null);
    }
}
