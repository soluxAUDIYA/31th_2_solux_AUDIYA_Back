package com.solux31th.audiya.domain.trip.tracking;

import java.util.Optional;

// 귀가 중 위치 판정 상태 저장소
public interface TripTrackingStore {

    Optional<TrackingState> find(Long tripId);

    void save(Long tripId, TrackingState state);

    void delete(Long tripId);
}
