package com.solux31th.audiya.domain.route.repository;

import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.util.List;

public interface SafetyFacilityRepository extends JpaRepository<SafetyFacility, Long> {

    // 위경도 사각형 안의 시설 (정확한 거리는 서비스에서 다시 거른다)
    List<SafetyFacility> findByLatitudeBetweenAndLongitudeBetween(
            BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng);

    List<SafetyFacility> findByFacilityTypeAndLatitudeBetweenAndLongitudeBetween(
            FacilityType facilityType, BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng);
}
