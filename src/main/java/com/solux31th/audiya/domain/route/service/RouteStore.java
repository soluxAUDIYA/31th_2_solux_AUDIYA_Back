package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.service.TripService;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 후보 경로 저장. 외부 API 호출이 끝난 뒤 짧은 트랜잭션으로 저장하려고 RouteService와 분리했다
@Component
@RequiredArgsConstructor
public class RouteStore {

    private final TripService tripService;
    private final RouteRepository routeRepository;

    // 다시 요청하면 이전 후보를 지우고 새로 저장한다.
    // 귀가 행을 잠가서, 귀가 시작과 동시에 와도 시작된 귀가의 선택 경로를 지우지 않게 한다
    @Transactional
    public List<Route> replaceCandidates(Long userId, Long tripId, List<Route> candidates) {
        Trip trip = tripService.getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() != TripStatus.READY) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_READY);
        }
        routeRepository.deleteByTripId(tripId);
        routeRepository.flush();
        return routeRepository.saveAll(candidates);
    }
}
