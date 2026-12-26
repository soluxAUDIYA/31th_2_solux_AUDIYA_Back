package com.solux31th.audiya.domain.trip.dto.request;

import com.solux31th.audiya.domain.trip.entity.TripEndType;
import jakarta.validation.constraints.NotNull;

// 귀가 종료 요청. endType: COMPLETED(도착) | CANCELLED(취소)
public record TripEndRequest(
        @NotNull(message = "REQUIRED")
        TripEndType endType
) {
}
