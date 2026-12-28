package com.solux31th.audiya.domain.auth.controller;

import com.solux31th.audiya.domain.auth.dto.request.LoginRequest;
import com.solux31th.audiya.domain.auth.dto.request.LogoutRequest;
import com.solux31th.audiya.domain.auth.dto.request.PasswordChangeRequest;
import com.solux31th.audiya.domain.auth.dto.request.PasswordResetRequest;
import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationConfirmRequest;
import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationRequest;
import com.solux31th.audiya.domain.auth.dto.request.TokenRefreshRequest;
import com.solux31th.audiya.domain.auth.dto.response.PhoneVerificationSendResponse;
import com.solux31th.audiya.domain.auth.dto.response.ResetTokenResponse;
import com.solux31th.audiya.domain.auth.dto.response.VerificationTokenResponse;
import com.solux31th.audiya.domain.auth.service.PasswordResetService;
import com.solux31th.audiya.domain.auth.service.PhoneVerificationService;
import com.solux31th.audiya.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;
import com.solux31th.audiya.domain.auth.dto.request.SignupRequest;
import com.solux31th.audiya.domain.auth.dto.response.AuthTokenResponse;
import com.solux31th.audiya.domain.auth.service.AuthService;

@Tag(name = "Auth", description = "인증 API")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final PhoneVerificationService phoneVerificationService;
    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    // 가입 인증번호 발송
    @Operation(summary = "가입 인증번호 발송", description = "재전송도 같은 API를 호출")
    @PostMapping("/signup/phone-verifications")
    public ApiResponse<PhoneVerificationSendResponse> sendSignupCode(
            @Valid @RequestBody PhoneVerificationRequest request,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(phoneVerificationService.sendSignupCode(request, httpRequest.getRemoteAddr()));
    }

    // 가입 인증번호 확인
    @Operation(summary = "가입 인증번호 확인", description = "전송된 인증번호를 확인")
    @PostMapping("/signup/phone-verifications/confirm")
    public ApiResponse<VerificationTokenResponse> confirmSignupCode(
            @Valid @RequestBody PhoneVerificationConfirmRequest request) {
        return ApiResponse.ok(phoneVerificationService.confirmSignupCode(request));
    }

    // 회원가입
    @Operation(summary = "회원가입")
    @PostMapping("/signup")
    public ApiResponse<AuthTokenResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ApiResponse.ok(authService.signup(request));
    }


    // 로그인
    @Operation(summary = "로그인")
    @PostMapping("/login")
    public ApiResponse<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    // 토큰 재발급
    @Operation(summary = "토큰 재발급")
    @PostMapping("/token/refresh")
    public ApiResponse<AuthTokenResponse> refresh(@Valid @RequestBody TokenRefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request));
    }

    // 로그아웃 (Bearer 토큰 필요)
    @Operation(summary = "로그아웃")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal Long userId,
                                    @Valid @RequestBody LogoutRequest request) {
        authService.logout(userId, request);
        return ApiResponse.ok();
    }

    // 비밀번호 재설정 인증번호 발송
    @Operation(summary = "비밀번호 재설정 인증번호 발송",
            description = "가입되지 않은 번호도 같은 성공 응답을 주고 문자는 보내지 않는다. 재전송도 같은 API를 호출")
    @PostMapping("/password/reset/phone-verifications")
    public ApiResponse<PhoneVerificationSendResponse> sendPasswordResetCode(
            @Valid @RequestBody PhoneVerificationRequest request,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(phoneVerificationService.sendPasswordResetCode(request, httpRequest.getRemoteAddr()));
    }

    // 비밀번호 재설정 인증번호 확인
    @Operation(summary = "비밀번호 재설정 인증번호 확인", description = "성공하면 10분 동안 한 번 쓸 수 있는 재설정 토큰을 발급")
    @PostMapping("/password/reset/phone-verifications/confirm")
    public ApiResponse<ResetTokenResponse> confirmPasswordResetCode(
            @Valid @RequestBody PhoneVerificationConfirmRequest request) {
        return ApiResponse.ok(phoneVerificationService.confirmPasswordResetCode(request));
    }

    // 비밀번호 재설정 (재설정 토큰 필요)
    @Operation(summary = "비밀번호 재설정", description = "성공하면 모든 기기에서 로그아웃된다")
    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.resetPassword(request);
        return ApiResponse.ok();
    }

    // 비밀번호 변경 (Bearer 토큰 필요)
    @Operation(summary = "비밀번호 변경", description = "로그인 상태에서 변경. 성공하면 지금 기기를 포함한 모든 기기에서 로그아웃된다")
    @PatchMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal Long userId,
                                            @Valid @RequestBody PasswordChangeRequest request) {
        authService.changePassword(userId, request);
        return ApiResponse.ok();
    }
}