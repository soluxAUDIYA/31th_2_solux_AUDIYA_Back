package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.request.UserPlaceCreateRequest;
import com.solux31th.audiya.domain.route.dto.request.UserPlaceUpdateRequest;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceResponse;
import com.solux31th.audiya.domain.route.entity.PlaceType;
import com.solux31th.audiya.domain.route.entity.UserPlace;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.UserPlaceRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.domain.auth.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserPlaceServiceTest {

    @Mock
    private UserPlaceRepository userPlaceRepository;

    @Mock
    private EntityManager entityManager;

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

    @Test
    @DisplayName("집이 이미 있으면 집을 또 등록할 수 없다")
    void createPlace_duplicatedHome() {
        given(entityManager.find(User.class, 1L, LockModeType.PESSIMISTIC_WRITE)).willReturn(mock(User.class));
        given(userPlaceRepository.existsByUserIdAndPlaceTypeAndDeletedAtIsNull(1L, PlaceType.HOME)).willReturn(true);

        assertThatThrownBy(() -> userPlaceService.createPlace(1L, new UserPlaceCreateRequest(
                PlaceType.HOME, "새집", null, new BigDecimal("37.5"), new BigDecimal("127.0"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.USER_PLACE_TYPE_DUPLICATED);
        verify(userPlaceRepository, never()).save(any());
    }

    @Test
    @DisplayName("기타 장소는 여러 개 등록할 수 있다")
    void createPlace_etcAllowsMany() {
        given(userPlaceRepository.save(any(UserPlace.class))).willAnswer(invocation -> invocation.getArgument(0));

        userPlaceService.createPlace(1L, new UserPlaceCreateRequest(
                PlaceType.ETC, "카페", null, new BigDecimal("37.5"), new BigDecimal("127.0")));

        verify(userPlaceRepository, never()).existsByUserIdAndPlaceTypeAndDeletedAtIsNull(any(), any());
    }

    @Test
    @DisplayName("기타 장소를 집으로 바꿀 때 다른 집이 있으면 거절한다")
    void updatePlace_toDuplicatedHome() {
        UserPlace etc = UserPlace.builder().userId(1L).placeType(PlaceType.ETC).placeName("카페")
                .latitude(new BigDecimal("37.5")).longitude(new BigDecimal("127.0")).build();
        given(userPlaceRepository.findByIdForUpdate(5L)).willReturn(Optional.of(etc));
        given(entityManager.find(User.class, 1L, LockModeType.PESSIMISTIC_WRITE)).willReturn(mock(User.class));
        given(userPlaceRepository.existsByUserIdAndPlaceTypeAndDeletedAtIsNullAndIdNot(1L, PlaceType.HOME, 5L))
                .willReturn(true);

        assertThatThrownBy(() -> userPlaceService.updatePlace(1L, 5L,
                new UserPlaceUpdateRequest(PlaceType.HOME, null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(RouteErrorCode.USER_PLACE_TYPE_DUPLICATED);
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
