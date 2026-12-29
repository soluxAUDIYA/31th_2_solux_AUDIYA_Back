package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.client.TmapClient;
import com.solux31th.audiya.domain.route.client.TmapRoute;
import com.solux31th.audiya.domain.route.dto.response.RouteCandidatesResponse;
import com.solux31th.audiya.domain.route.dto.response.RouteSelectResponse;
import com.solux31th.audiya.domain.route.entity.AccidentZone;
import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.AccidentZoneRepository;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.service.TripService;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// 후보 경로 탐색과 경로 선택 (구현 세부 기준 5번)
// 1) 최단 경로: TMAP 보행자 경로 (shortest-search-option)
// 2) 후보 생성: 최단 경로 주변에서 CCTV·가로등이 밀집한 지점을 경유지로 넣어 2~3개 더 요청
// 3) 점수화: RouteScorer
// 4) 최단보다 30% 넘게 돌아가는 후보는 제외하고, 점수 1위가 최단보다 높으면 안심 경로(SAFE)로 저장.
//    아니면 최단 경로 하나만 저장해 "최단 = 안심"으로 보여준다
@Slf4j
@Service
public class RouteService {

    private final TripService tripService;
    private final TmapClient tmapClient;
    private final RouteScorer routeScorer;
    private final WaypointPicker waypointPicker;
    private final SafetyFacilityService safetyFacilityService;
    private final AccidentZoneRepository accidentZoneRepository;
    private final RouteRepository routeRepository;
    private final RouteStore routeStore;
    private final String shortestSearchOption;
    private final double maxDetourRatio;

    public RouteService(TripService tripService, TmapClient tmapClient, RouteScorer routeScorer,
                        WaypointPicker waypointPicker, SafetyFacilityService safetyFacilityService,
                        AccidentZoneRepository accidentZoneRepository, RouteRepository routeRepository,
                        RouteStore routeStore,
                        @Value("${app.route.shortest-search-option:10}") String shortestSearchOption,
                        @Value("${app.route.max-detour-ratio:1.3}") double maxDetourRatio) {
        this.tripService = tripService;
        this.tmapClient = tmapClient;
        this.routeScorer = routeScorer;
        this.waypointPicker = waypointPicker;
        this.safetyFacilityService = safetyFacilityService;
        this.accidentZoneRepository = accidentZoneRepository;
        this.routeRepository = routeRepository;
        this.routeStore = routeStore;
        this.shortestSearchOption = shortestSearchOption;
        this.maxDetourRatio = maxDetourRatio;
    }

    // 외부 API 호출 동안 DB 트랜잭션을 잡지 않도록 이 메서드에는 @Transactional을 붙이지 않는다.
    public RouteCandidatesResponse createCandidates(Long userId, Long tripId) {
        Trip trip = tripService.getOwnedTrip(userId, tripId);
        if (trip.getStatus() != TripStatus.READY) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_READY);
        }
        GeoPoint origin = GeoPoint.of(trip.getOriginLat(), trip.getOriginLng());
        GeoPoint destination = GeoPoint.of(trip.getDestinationLat(), trip.getDestinationLng());

        TmapRoute shortest = tmapClient.findPedestrianRoute(origin, destination, shortestSearchOption);

        // 경유지 고르기: 최단 경로 주변(경유지 탐색 범위) 시설
        List<SafetyFacility> nearbyFacilities = safetyFacilityService.findInBox(
                GeoUtils.boundingBox(shortest.path(), waypointPicker.searchRadius()), null);
        List<TmapRoute> alternatives = fetchAlternatives(origin, destination, shortest,
                waypointPicker.pick(shortest.path(), nearbyFacilities));

        // 점수 계산: 모든 후보 경로를 덮는 범위의 시설과 사고다발지역
        List<GeoPoint> allPoints = new ArrayList<>(shortest.path());
        alternatives.forEach(route -> allPoints.addAll(route.path()));
        List<SafetyFacility> facilities = safetyFacilityService.findInBox(
                GeoUtils.boundingBox(allPoints, routeScorer.facilityMargin()), null);
        GeoUtils.BoundingBox zoneBox = GeoUtils.boundingBox(allPoints, routeScorer.accidentZoneMargin());
        List<AccidentZone> accidentZones = accidentZoneRepository.findByCenterLatBetweenAndCenterLngBetween(
                BigDecimal.valueOf(zoneBox.minLat()), BigDecimal.valueOf(zoneBox.maxLat()),
                BigDecimal.valueOf(zoneBox.minLng()), BigDecimal.valueOf(zoneBox.maxLng()));

        RouteScorer.RouteScore shortestScore = routeScorer.score(shortest.path(), facilities, accidentZones);
        List<Route> candidates = new ArrayList<>();
        candidates.add(toRoute(tripId, RouteType.SHORTEST, shortest, shortestScore));

        double maxDistance = shortest.totalDistance() * maxDetourRatio;
        alternatives.stream()
                .filter(route -> route.totalDistance() <= maxDistance)
                .map(route -> new ScoredRoute(route, routeScorer.score(route.path(), facilities, accidentZones)))
                .filter(scored -> scored.score().safetyScore().compareTo(shortestScore.safetyScore()) > 0)
                .max(Comparator.comparing((ScoredRoute scored) -> scored.score().safetyScore())
                        .thenComparing(scored -> -scored.route().totalDistance()))
                .ifPresent(best -> candidates.add(toRoute(tripId, RouteType.SAFE, best.route(), best.score())));

        return RouteCandidatesResponse.of(tripId, routeStore.replaceCandidates(userId, tripId, candidates));
    }

    // 귀가 행을 잠가서 경로 선택과 귀가 시작이 동시에 와도 시작 후에 경로가 바뀌지 않게 한다
    @Transactional
    public RouteSelectResponse selectRoute(Long userId, Long tripId, Long routeId) {
        Trip trip = tripService.getOwnedTripForUpdate(userId, tripId);
        if (trip.getStatus() != TripStatus.READY) {
            throw new BusinessException(TripErrorCode.TRIP_NOT_READY);
        }
        Route route = routeRepository.findById(routeId)
                .orElseThrow(() -> new BusinessException(RouteErrorCode.ROUTE_NOT_FOUND));
        if (!route.getTripId().equals(tripId)) {
            throw new BusinessException(RouteErrorCode.ROUTE_NOT_IN_TRIP);
        }
        routeRepository.findByTripId(tripId).forEach(Route::unselect);
        route.select();
        return new RouteSelectResponse(tripId, route.getId(), true);
    }

    // 경유지마다 한 번씩 TMAP을 호출한다. 실패한 호출은 건너뛰고, 최단 경로와 같은 경로는 뺀다
    private List<TmapRoute> fetchAlternatives(GeoPoint origin, GeoPoint destination, TmapRoute shortest,
                                              List<GeoPoint> waypoints) {
        List<TmapRoute> alternatives = new ArrayList<>();
        for (GeoPoint waypoint : waypoints) {
            try {
                TmapRoute route = tmapClient.findPedestrianRoute(origin, destination, shortestSearchOption,
                        List.of(waypoint));
                boolean duplicate = route.path().equals(shortest.path())
                        || alternatives.stream().anyMatch(other -> other.path().equals(route.path()));
                if (!duplicate) {
                    alternatives.add(route);
                }
            } catch (BusinessException e) {
                log.warn("안심 경로 후보 탐색 실패 (경유지 {},{}): {}", waypoint.lat(), waypoint.lng(), e.getMessage());
            }
        }
        return alternatives;
    }

    private Route toRoute(Long tripId, RouteType type, TmapRoute route, RouteScorer.RouteScore score) {
        return Route.builder()
                .tripId(tripId)
                .routeType(type)
                .totalDistance(route.totalDistance())
                .totalTime(route.totalTime())
                .safetyScore(score.safetyScore())
                .cctvCount(score.cctvCount())
                .brightRatio(score.brightRatio())
                .hasAccidentZone(score.hasAccidentZone())
                .path(PathCodec.encode(route.path()))
                .build();
    }

    private record ScoredRoute(TmapRoute route, RouteScorer.RouteScore score) {
    }
}
