package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class TripServiceAuth {
    private TripServiceAuth() {}

    static void verify(Long userId, String authorization, String serviceToken) {
        if (userId != null) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (serviceToken.isBlank() || authorization == null || !MessageDigest.isEqual(
                ("Bearer " + serviceToken).getBytes(StandardCharsets.UTF_8),
                authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }
}
