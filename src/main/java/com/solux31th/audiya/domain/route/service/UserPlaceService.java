package com.solux31th.audiya.domain.route.service;

import com.solux31th.audiya.domain.route.dto.request.UserPlaceCreateRequest;
import com.solux31th.audiya.domain.route.dto.request.UserPlaceUpdateRequest;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceCreateResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceListResponse;
import com.solux31th.audiya.domain.route.dto.response.UserPlaceResponse;
import com.solux31th.audiya.domain.route.entity.UserPlace;
import com.solux31th.audiya.domain.route.exception.RouteErrorCode;
import com.solux31th.audiya.domain.route.repository.UserPlaceRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserPlaceService {

    private final UserPlaceRepository userPlaceRepository;

    public UserPlaceListResponse getPlaces(Long userId) {
        return UserPlaceListResponse.from(userPlaceRepository.findByUserIdAndDeletedAtIsNullOrderByCreatedAtAsc(userId));
    }

    @Transactional
    public UserPlaceCreateResponse createPlace(Long userId, UserPlaceCreateRequest request) {
        UserPlace place = UserPlace.builder()
                .userId(userId)
                .placeType(request.placeType())
                .placeName(normalizeName(request.placeName()))
                .address(request.address())
                .latitude(request.latitude())
                .longitude(request.longitude())
                .build();
        return new UserPlaceCreateResponse(userPlaceRepository.save(place).getId());
    }

    @Transactional
    public UserPlaceResponse updatePlace(Long userId, Long userPlaceId, UserPlaceUpdateRequest request) {
        UserPlace place = getOwnedPlace(userId, userPlaceId);
        place.update(request.placeType(),
                request.placeName() == null ? null : normalizeName(request.placeName()),
                request.address(), request.latitude(), request.longitude());
        return UserPlaceResponse.from(place);
    }

    @Transactional
    public void deletePlace(Long userId, Long userPlaceId) {
        getOwnedPlace(userId, userPlaceId).delete(LocalDateTime.now());
    }

    private UserPlace getOwnedPlace(Long userId, Long userPlaceId) {
        UserPlace place = userPlaceRepository.findByIdForUpdate(userPlaceId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(RouteErrorCode.USER_PLACE_NOT_FOUND));
        if (!place.isOwnedBy(userId)) {
            throw new BusinessException(RouteErrorCode.USER_PLACE_ACCESS_DENIED);
        }
        return place;
    }

    // 앞뒤 공백을 지운다. strip()은 전각 공백 같은 유니코드 공백도 지운다. 남는 글자가 없으면 거절
    private String normalizeName(String placeName) {
        String name = placeName.strip();
        if (name.isEmpty()) {
            throw new BusinessException(RouteErrorCode.INVALID_PLACE_NAME);
        }
        return name;
    }
}
