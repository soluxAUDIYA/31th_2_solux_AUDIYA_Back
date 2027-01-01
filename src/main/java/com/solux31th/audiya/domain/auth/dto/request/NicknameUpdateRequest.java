package com.solux31th.audiya.domain.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record NicknameUpdateRequest(
        // 회원가입과 같은 규칙
        @NotBlank(message = "NICKNAME_INVALID")
        @Pattern(regexp = "^[가-힣a-zA-Z0-9@_^.]{2,12}$", message = "NICKNAME_INVALID")
        String nickname
) {
}
