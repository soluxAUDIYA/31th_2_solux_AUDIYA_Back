package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.request.UserPlaceCreateRequest;
import com.solux31th.audiya.domain.route.dto.request.UserPlaceUpdateRequest;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceResponse;
import com.solux31th.audiya.domain.route.entity.PlaceType;
import com.solux31th.audiya.domain.route.entity.UserPlace;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.UserPlaceRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class UserPlaceServiceTest {

    @Mock
    private UserPlaceRepository userPlaceRepository;

    @InjectMocks
    private UserPlaceService userPlaceService;

    @Test
    @DisplayName("보낸 필드만 수정되고 나머지는 그대로다")
    void updatePlace_partial() {
        given(userPlaceRepository.findByIdForUpdate(1L)).willReturn(Optional.of(home(1L)));

        UserPlaceResponse response = userPlaceService.updatePlace(1L, 1L,
                new UserPlaceUpdateRequest(null, " 자취방 ", null, null, null));

        assertThat(response.placeName()).isEqualTo("자취방");
        assertThat(response.placeType()).isEqualTo(PlaceType.HOME);
        assertThat(response.latitude()).isEqualByComparingTo(new BigDecimal("37.5571"));
    }

    @Test
    @DisplayName("다른 사용자의 장소는 수정할 수 없다")
    void updatePlace_otherUser() {
        given(userPlaceRepository.findByIdForUpdate(1L)).willReturn(Optional.of(home(2L)));

        assertThatThrownBy(() -> userPlaceService.updatePlace(1L, 1L,
                new UserPlaceUpdateRequest(null, "자취방", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.USER_PLACE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("공백만 있는 이름(전각 공백 포함)으로는 수정할 수 없다")
    void updatePlace_blankName() {
        given(userPlaceRepository.findByIdForUpdate(1L)).willReturn(Optional.of(home(1L)));

        assertThatThrownBy(() -> userPlaceService.updatePlace(1L, 1L,
                new UserPlaceUpdateRequest(null, "\u2003 ", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.INVALID_PLACE_NAME);
    }

    @Test
    @DisplayName("공백만 있는 이름으로는 등록할 수 없다")
    void createPlace_blankName() {
        assertThatThrownBy(() -> userPlaceService.createPlace(1L, new UserPlaceCreateRequest(
                PlaceType.ETC, "\u3000", null, new BigDecimal("37.5"), new BigDecimal("127.0"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.INVALID_PLACE_NAME);
    }

    private UserPlace home(Long userId) {
        return UserPlace.builder()
                .userId(userId)
                .placeType(PlaceType.HOME)
                .placeName("우리집")
                .latitude(new BigDecimal("37.5571"))
                .longitude(new BigDecimal("126.9450"))
                .build();
    }
}
