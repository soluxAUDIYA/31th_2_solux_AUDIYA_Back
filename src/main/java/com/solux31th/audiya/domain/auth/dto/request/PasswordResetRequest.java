package com.solux31th.audiya.domain.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 비밀번호 재설정 요청. 재설정 인증번호 확인에서 받은 토큰으로 새 비밀번호를 설정한다
public record PasswordResetRequest(
        @NotBlank(message = "RESET_TOKEN_INVALID")
        String resetToken,

        // 영문, 숫자, 특수문자를 모두 포함한 8~20자, 공백 불가 (가입과 같은 규칙)
        @NotBlank(message = "PASSWORD_INVALID")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s])\\S{8,20}$", message = "PASSWORD_INVALID")
        String newPassword,

        @NotBlank(message = "PASSWORD_MISMATCH")
        String newPasswordConfirm
) {
}
