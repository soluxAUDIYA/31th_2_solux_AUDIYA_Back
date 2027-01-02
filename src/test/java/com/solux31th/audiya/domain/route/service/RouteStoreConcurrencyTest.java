package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.entity.Route;
import com.solux31th.audiya.domain.route.entity.RouteType;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.PathCodec;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.exception.TripErrorCode;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.domain.trip.service.TripService;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

// 후보 교체(RouteStore)와 귀가 시작(TripService)이 같은 귀가 행 잠금을 쓰는지 실제 DB(MySQL)로 확인한다.
// 먼저 잠금을 잡은 쪽이 커밋할 때까지 다른 쪽이 기다렸다가, 바뀐 상태를 보고 판단해야 한다.
// MySQL(InnoDB)이 필요하다. contextLoads와 같은 DB 환경변수로 실행한다.
@SpringBootTest
class RouteStoreConcurrencyTest {

    // 두 번째 요청이 시작된 뒤 이 시간 동안 끝나지 않으면 잠금에 막혀 있다고 본다.
    // 잠금이 없으면 두 번째 요청은 DB 조회 몇 번이라 이보다 훨씬 빨리 끝난다
    private static final long BLOCK_CHECK_MILLIS = 1_000;

    @Autowired
    private RouteStore routeStore;
    @Autowired
    private TripService tripService;
    @Autowired
    private TripRepository tripRepository;
    @Autowired
    private RouteRepository routeRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private final List<Long> tripIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        tripIds.forEach(tripId -> {
            routeRepository.findByTripId(tripId).forEach(routeRepository::delete);
            tripRepository.deleteById(tripId);
        });
    }

    @Test
    @DisplayName("시작이 먼저 커밋되면, 기다리던 후보 교체는 IN_PROGRESS를 보고 거부되고 선택 경로는 남는다")
    void startFirst_thenReplaceRejected() throws Exception {
        long userId = newUserId();
        Long tripId = saveReadyTrip(userId);
        Long selectedRouteId = saveSelectedRoute(tripId);

        Race race = race(
                () -> tripService.startTrip(userId, tripId),
                () -> routeStore.replaceCandidates(userId, tripId, newCandidates(tripId)));

        race.assertSecondWaitedForFirstCommit();
                assertThat(race.secondErrorCode()).isEqualTo(TripErrorCode.TRIP_NOT_READY);

        assertThat(tripRepository.findById(tripId).orElseThrow().getStatus()).isEqualTo(TripStatus.IN_PROGRESS);
        assertThat(routeRepository.findByTripIdAndSelectedTrue(tripId))
                .get().extracting(Route::getId).isEqualTo(selectedRouteId);
    }

    @Test
    @DisplayName("후보 교체가 먼저 커밋되면, 기다리던 시작은 새 후보에 선택된 경로가 없음을 보고 거부된다")
    void replaceFirst_thenStartChecksNewCandidates() throws Exception {
        long userId = newUserId();
        Long tripId = saveReadyTrip(userId);
        saveSelectedRoute(tripId);

        Race race = race(
                () -> routeStore.replaceCandidates(userId, tripId, newCandidates(tripId)),
                () -> tripService.startTrip(userId, tripId));

        race.assertSecondWaitedForFirstCommit();
                assertThat(race.secondErrorCode()).isEqualTo(TripErrorCode.ROUTE_NOT_SELECTED);

        assertThat(tripRepository.findById(tripId).orElseThrow().getStatus()).isEqualTo(TripStatus.READY);
        List<Route> routes = routeRepository.findByTripId(tripId);
        assertThat(routes).hasSize(2).noneMatch(Route::isSelected);
    }

    // first를 트랜잭션 안에서 실행해 귀가 행 잠금을 잡은 채로 둔다.
    // second가 시작된 것을 확인한 뒤 BLOCK_CHECK_MILLIS 동안 기다려서, 그때까지 second가 끝나지 않았으면
    // (= 잠금 때문에 막혀 있으면) 그제서야 first를 커밋한다.
    // 잠금을 쓰지 않는 구현이면 second는 DB 조회 몇 번이라 바로 끝나므로 blockedWhileFirstHeld가 false가 된다
    private Race race(Runnable first, Runnable second) throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicLong firstReleasingAt = new AtomicLong();
        AtomicLong secondFinishedAt = new AtomicLong();
        AtomicReference<Throwable> firstError = new AtomicReference<>();
        AtomicReference<Throwable> secondError = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        CompletableFuture<Void> firstTask = CompletableFuture.runAsync(() -> {
            try {
                tx.executeWithoutResult(status -> {
                    first.run();
                    firstLocked.countDown();
                    await(releaseFirst);
                    // 커밋(잠금 해제) 직전 시각. 커밋이 끝난 뒤 기록하면 순서가 뒤바뀔 수 있다
                    firstReleasingAt.set(System.nanoTime());
                });
            } catch (Throwable e) {
                firstError.set(e);
            } finally {
                firstLocked.countDown();
            }
        }, executor);
        CompletableFuture<Void> secondTask = CompletableFuture.runAsync(() -> {
            try {
                await(firstLocked);
                secondStarted.countDown();
                second.run();
            } catch (Throwable e) {
                secondError.set(e);
            } finally {
                secondStarted.countDown();
                secondFinishedAt.set(System.nanoTime());
            }
        }, executor);

        boolean blockedWhileFirstHeld;
        try {
            await(firstLocked);
            await(secondStarted);
            sleep(BLOCK_CHECK_MILLIS);
            blockedWhileFirstHeld = !secondTask.isDone();
        } finally {
            releaseFirst.countDown();
        }
        try {
            CompletableFuture.allOf(firstTask, secondTask).get(15, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        return new Race(firstError.get(), secondError.get(), blockedWhileFirstHeld,
                firstReleasingAt.get(), secondFinishedAt.get());
    }

    private record Race(Throwable firstError, Throwable secondError, boolean blockedWhileFirstHeld,
                        long firstReleasingAt, long secondFinishedAt) {

        // 먼저 first가 성공했는지 본다. first가 실패하면 잠금 자체가 없으므로 그 원인을 그대로 보여준다.
        // 그다음 second가 first의 잠금 때문에 막혀 있었고, first가 잠금을 풀기 시작한 뒤에 끝났는지 본다
        void assertSecondWaitedForFirstCommit() {
            assertThat(firstError).as("첫 번째 요청이 실패했습니다: %s", firstError).isNull();
            assertThat(blockedWhileFirstHeld)
                    .as("두 번째 요청이 귀가 행 잠금을 기다리지 않았습니다 (second 결과: %s)", secondError)
                    .isTrue();
            assertThat(secondFinishedAt).isGreaterThan(firstReleasingAt);
        }

        ErrorCode secondErrorCode() {
            assertThat(secondError).as("두 번째 요청이 거부되지 않았습니다").isInstanceOf(BusinessException.class);
            return ((BusinessException) secondError).getErrorCode();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("대기 시간 초과");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Long saveReadyTrip(long userId) {
        Trip trip = tripRepository.save(Trip.builder()
                .userId(userId)
                .originName("숙명여대 정문")
                .originLat(new BigDecimal("37.5465000"))
                .originLng(new BigDecimal("126.9648000"))
                .destinationName("숙대입구역")
                .destinationLat(new BigDecimal("37.5448000"))
                .destinationLng(new BigDecimal("126.9721000"))
                .build());
        tripIds.add(trip.getId());
        return trip.getId();
    }

    private Long saveSelectedRoute(Long tripId) {
        Route route = route(tripId, RouteType.SAFE);
        route.select();
        return routeRepository.save(route).getId();
    }

    private List<Route> newCandidates(Long tripId) {
        return List.of(route(tripId, RouteType.SHORTEST), route(tripId, RouteType.SAFE));
    }

    private Route route(Long tripId, RouteType type) {
        return Route.builder()
                .tripId(tripId)
                .routeType(type)
                .totalDistance(700)
                .totalTime(600)
                .safetyScore(new BigDecimal("50.0"))
                .cctvCount(3)
                .brightRatio(new BigDecimal("0.50"))
                .hasAccidentZone(false)
                .path(PathCodec.encode(List.of(new GeoPoint(37.5465, 126.9648), new GeoPoint(37.5448, 126.9721))))
                .build();
    }

    // 실제 사용자와 겹치지 않는 큰 값. 사용자당 진행 중 귀가 1건 제약에 다른 테스트와 부딪히지 않게 한다
    private static long newUserId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000_000L, 2_000_000_000_000L);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
