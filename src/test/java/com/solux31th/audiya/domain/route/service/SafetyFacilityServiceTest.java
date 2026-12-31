package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.response.SafetyFacilityListResponse;
import com.solux31th.audiya.domain.route.entity.FacilityType;
import com.solux31th.audiya.domain.route.entity.SafetyFacility;
import com.solux31th.audiya.domain.route.repository.SafetyFacilityRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class SafetyFacilityServiceTest {

    private static final BigDecimal LAT = new BigDecimal("37.5465");
    private static final BigDecimal LNG = new BigDecimal("126.9648");

    @Mock
    private SafetyFacilityRepository safetyFacilityRepository;

    @Test
    @DisplayName("300m 안은 하나씩 가까운 순으로, 300~500m는 격자로 묶어서, 500m 밖은 빼고 돌려준다")
    void nearAndClusters() {
        SafetyFacilityService service = new SafetyFacilityService(safetyFacilityRepository, 300, 100);
        given(safetyFacilityRepository.findByLatitudeBetweenAndLongitudeBetween(any(), any(), any(), any()))
                .willReturn(List.of(
                        facility(1L, 37.5475, 126.9648),   // 약 110m
                        facility(2L, 37.5467, 126.9648),   // 약 22m
                        facility(3L, 37.5500, 126.9648),   // 약 390m (클러스터)
                        facility(4L, 37.55005, 126.96485), // 약 395m (같은 칸)
                        facility(5L, 37.5520, 126.9648))); // 약 610m (제외)

        SafetyFacilityListResponse response = service.getNearby(LAT, LNG, 500, null);

        assertThat(response.facilities()).extracting(SafetyFacilityListResponse.FacilityItem::safetyFacilityId)
                .containsExactly(2L, 1L);
        assertThat(response.clusters()).hasSize(1);
        assertThat(response.clusters().get(0).count()).isEqualTo(2);
    }

    private SafetyFacility facility(Long id, double lat, double lng) {
        SafetyFacility facility = SafetyFacility.builder()
                .facilityType(FacilityType.CCTV)
                .latitude(BigDecimal.valueOf(lat))
                .longitude(BigDecimal.valueOf(lng))
                .build();
        ReflectionTestUtils.setField(facility, "id", id);
        return facility;
    }
}
