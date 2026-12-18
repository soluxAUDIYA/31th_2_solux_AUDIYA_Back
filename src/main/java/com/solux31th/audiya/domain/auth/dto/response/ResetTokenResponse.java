package com.solux31th.audiya.domain.auth.dto.response;

public record ResetTokenResponse(String resetToken, int expiresInSeconds) {
}
