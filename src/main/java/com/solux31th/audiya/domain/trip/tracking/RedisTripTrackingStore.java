package com.solux31th.audiya.domain.trip.tracking;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

// Redis 해시 trip:tracking:{tripId}. 귀가가 끝나지 않고 방치돼도 12시간 뒤 사라진다
@Component
@RequiredArgsConstructor
public class RedisTripTrackingStore implements TripTrackingStore {

    private static final Duration TTL = Duration.ofHours(12);

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<TrackingState> find(Long tripId) {
        Map<Object, Object> hash = redisTemplate.opsForHash().entries(key(tripId));
        if (hash == null || hash.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new TrackingState(
                toDouble(hash.get("lastLat")),
                toDouble(hash.get("lastLng")),
                toDateTime(hash.get("lastRecordedAt")),
                toInt(hash.get("offRouteCount"), 0),
                "1".equals(hash.get("offRouteNotified")),
                toDouble(hash.get("anchorLat")),
                toDouble(hash.get("anchorLng")),
                toDateTime(hash.get("anchorAt")),
                "1".equals(hash.get("stoppedNotified")),
                toInteger(hash.get("remainingDistance")),
                toInteger(hash.get("etaSeconds")),
                toInt(hash.get("jumpCount"), 0),
                toDoubleOrZero(hash.get("anchorPathDistance")),
                toDouble(hash.get("moveRefLat")),
                toDouble(hash.get("moveRefLng"))));
    }

    @Override
    public void save(Long tripId, TrackingState state) {
        Map<String, String> hash = new HashMap<>();
        put(hash, "lastLat", state.lastLat());
        put(hash, "lastLng", state.lastLng());
        put(hash, "lastRecordedAt", state.lastRecordedAt());
        put(hash, "offRouteCount", state.offRouteCount());
        hash.put("offRouteNotified", state.offRouteNotified() ? "1" : "0");
        put(hash, "anchorLat", state.anchorLat());
        put(hash, "anchorLng", state.anchorLng());
        put(hash, "anchorAt", state.anchorAt());
        hash.put("stoppedNotified", state.stoppedNotified() ? "1" : "0");
        put(hash, "remainingDistance", state.remainingDistance());
        put(hash, "etaSeconds", state.etaSeconds());
        put(hash, "jumpCount", state.jumpCount());
        put(hash, "anchorPathDistance", state.anchorPathDistance());
        put(hash, "moveRefLat", state.moveRefLat());
        put(hash, "moveRefLng", state.moveRefLng());

        String key = key(tripId);
        redisTemplate.delete(key);
        redisTemplate.opsForHash().putAll(key, hash);
        redisTemplate.expire(key, TTL);
    }

    @Override
    public void delete(Long tripId) {
        redisTemplate.delete(key(tripId));
    }

    private static String key(Long tripId) {
        return "trip:tracking:" + tripId;
    }

    private static double toDoubleOrZero(Object value) {
        Double parsed = toDouble(value);
        return parsed == null ? 0 : parsed;
    }

    private static void put(Map<String, String> hash, String field, Object value) {
        if (value != null) {
            hash.put(field, value.toString());
        }
    }

    private static Double toDouble(Object value) {
        return value == null ? null : Double.valueOf(value.toString());
    }

    private static Integer toInteger(Object value) {
        return value == null ? null : Integer.valueOf(value.toString());
    }

    private static int toInt(Object value, int defaultValue) {
        return value == null ? defaultValue : Integer.parseInt(value.toString());
    }

    private static LocalDateTime toDateTime(Object value) {
        return value == null ? null : LocalDateTime.parse(value.toString());
    }
}
