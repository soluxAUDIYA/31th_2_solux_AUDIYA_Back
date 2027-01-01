package com.solux31th.audiya.domain.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 로그인 상태의 비밀번호 변경 요청
public record PasswordChangeRequest(
        @NotBlank(message = "PASSWORD_REQUIRED")
        String currentPassword,

        // 영문, 숫자, 특수문자를 모두 포함한 8~20자, 공백 불가 (가입과 같은 규칙)
        @NotBlank(message = "PASSWORD_INVALID")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s])\\S{8,20}$", message = "PASSWORD_INVALID")
        String newPassword,

        @NotBlank(message = "PASSWORD_MISMATCH")
        String newPasswordConfirm
) {
}
