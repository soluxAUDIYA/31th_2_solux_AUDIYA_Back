package com.solux31th.audiya.domain.route.repository;

import com.solux31th.audiya.domain.route.entity.AccidentZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.math.BigDecimal;
import java.util.List;

public interface AccidentZoneRepository extends JpaRepository<AccidentZone, Long> {

    // 중심 좌표가 위경도 사각형 안에 있는 사고다발지역
    List<AccidentZone> findByCenterLatBetweenAndCenterLngBetween(
            BigDecimal minLat, BigDecimal maxLat, BigDecimal minLng, BigDecimal maxLng);
}
