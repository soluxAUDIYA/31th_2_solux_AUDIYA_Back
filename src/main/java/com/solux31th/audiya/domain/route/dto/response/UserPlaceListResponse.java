package com.solux31th.audiya.domain.route.dto.response;

import com.solux31th.audiya.domain.route.entity.UserPlace;

import java.util.List;

public record UserPlaceListResponse(List<UserPlaceResponse> places) {

    public static UserPlaceListResponse from(List<UserPlace> places) {
        return new UserPlaceListResponse(places.stream().map(UserPlaceResponse::from).toList());
    }
}
