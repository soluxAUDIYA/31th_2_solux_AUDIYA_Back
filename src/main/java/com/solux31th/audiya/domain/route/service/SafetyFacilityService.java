package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.response.SafetyFacilityListResponse;
import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.repository.SafetyFacilityRepository;
import com.solux31th.audiya.domain.route.support.GeoPoint;
import com.solux31th.audiya.domain.route.support.GeoUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 지도에 보여 줄 CCTV·가로등 조회 (구현 세부 기준 2번)
// - 현재 위치 중심 300m 안은 하나씩, 줌아웃(최대 500m) 시 그 바깥은 격자로 묶어서(클러스터) 내려준다
@Service
@Transactional(readOnly = true)
public class SafetyFacilityService {

    private static final double METERS_PER_DEGREE_LAT = 111_320;

    private final SafetyFacilityRepository safetyFacilityRepository;
    private final int detailRadius;
    private final double clusterCell;

    public SafetyFacilityService(SafetyFacilityRepository safetyFacilityRepository,
                                 @Value("${app.route.map.detail-radius-m:300}") int detailRadius,
                                 @Value("${app.route.map.cluster-cell-m:100}") double clusterCell) {
        this.safetyFacilityRepository = safetyFacilityRepository;
        this.detailRadius = detailRadius;
        this.clusterCell = clusterCell;
    }

    // type이 null이면 CCTV와 가로등을 모두 조회한다
    public SafetyFacilityListResponse getNearby(BigDecimal lat, BigDecimal lng, int radiusMeters, FacilityType type) {
        GeoPoint center = GeoPoint.of(lat, lng);
        List<SafetyFacilityListResponse.FacilityItem> near = new ArrayList<>();
        List<SafetyFacility> far = new ArrayList<>();
        for (SafetyFacility facility : findInBox(GeoUtils.boundingBox(center, radiusMeters), type)) {
            int distance = (int) Math.round(GeoUtils.distance(center, locate(facility)));
            if (distance > radiusMeters) {
                continue;
            }
            if (distance <= detailRadius) {
                near.add(new SafetyFacilityListResponse.FacilityItem(facility.getId(), facility.getFacilityType(),
                        facility.getLatitude(), facility.getLongitude(), distance));
            } else {
                far.add(facility);
            }
        }
        near.sort(Comparator.comparingInt(SafetyFacilityListResponse.FacilityItem::distance));
        return new SafetyFacilityListResponse(near, cluster(far, center.lat()));
    }

    // 사각형(bbox) 안의 시설. 경로 점수 계산 등 다른 서비스에서도 쓴다
    public List<SafetyFacility> findInBox(GeoUtils.BoundingBox box, FacilityType type) {
        BigDecimal minLat = BigDecimal.valueOf(box.minLat());
        BigDecimal maxLat = BigDecimal.valueOf(box.maxLat());
        BigDecimal minLng = BigDecimal.valueOf(box.minLng());
        BigDecimal maxLng = BigDecimal.valueOf(box.maxLng());
        if (type == null) {
            return safetyFacilityRepository.findByLatitudeBetweenAndLongitudeBetween(minLat, maxLat, minLng, maxLng);
        }
        return safetyFacilityRepository.findByFacilityTypeAndLatitudeBetweenAndLongitudeBetween(
                type, minLat, maxLat, minLng, maxLng);
    }

    // 시설 종류별로 cluster-cell(m) 크기 격자 칸에 묶는다
    private List<SafetyFacilityListResponse.ClusterItem> cluster(List<SafetyFacility> facilities, double referenceLat) {
        double cellLat = clusterCell / METERS_PER_DEGREE_LAT;
        double cellLng = clusterCell / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(referenceLat)));
        Map<String, List<SafetyFacility>> cells = new LinkedHashMap<>();
        for (SafetyFacility facility : facilities) {
            long row = (long) Math.floor(facility.getLatitude().doubleValue() / cellLat);
            long col = (long) Math.floor(facility.getLongitude().doubleValue() / cellLng);
            cells.computeIfAbsent(facility.getFacilityType() + ":" + row + ":" + col, key -> new ArrayList<>())
                    .add(facility);
        }
        List<SafetyFacilityListResponse.ClusterItem> clusters = new ArrayList<>();
        for (List<SafetyFacility> cell : cells.values()) {
            double sumLat = 0;
            double sumLng = 0;
            for (SafetyFacility facility : cell) {
                sumLat += facility.getLatitude().doubleValue();
                sumLng += facility.getLongitude().doubleValue();
            }
            clusters.add(new SafetyFacilityListResponse.ClusterItem(cell.get(0).getFacilityType(),
                    scale(sumLat / cell.size()), scale(sumLng / cell.size()), cell.size()));
        }
        return clusters;
    }

    private static GeoPoint locate(SafetyFacility facility) {
        return GeoPoint.of(facility.getLatitude(), facility.getLongitude());
    }

    private static BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP);
    }
}
