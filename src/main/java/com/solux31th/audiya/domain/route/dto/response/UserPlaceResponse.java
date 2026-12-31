package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.entity.PlaceType;
import com.solux31th.audiya.domain.route.entity.UserPlace;

import java.math.BigDecimal;

public record UserPlaceResponse(
        Long userPlaceId,
        PlaceType placeType,
        String placeName,
        String address,
        BigDecimal latitude,
        BigDecimal longitude
) {
    public static UserPlaceResponse from(UserPlace place) {
        return new UserPlaceResponse(place.getId(), place.getPlaceType(), place.getPlaceName(), place.getAddress(),
                place.getLatitude(), place.getLongitude());
    }
}
