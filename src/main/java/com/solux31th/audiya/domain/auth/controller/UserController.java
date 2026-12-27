package com.solux31th.audiya.domain.auth.controller;

import com.solux31th.audiya.domain.auth.dto.request.NicknameUpdateRequest;
import com.solux31th.audiya.domain.auth.dto.response.NicknameResponse;
import com.solux31th.audiya.domain.auth.dto.response.UserMeResponse;
import com.solux31th.audiya.domain.auth.service.UserService;
import com.solux31th.audiya.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.annotation.CurrentSecurityContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User", description = "내 정보 API")
@RestController
@RequestMapping("/users/me")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    // 내 정보 조회 (Bearer 토큰 필요)
    @Operation(summary = "내 정보 조회")
    @GetMapping
    public ApiResponse<UserMeResponse> getMe(@AuthenticationPrincipal Long userId,
                                             @CurrentSecurityContext(expression = "authentication?.details") Long credentialVersion) {
        return ApiResponse.ok(userService.getMe(userId, credentialVersion));
    }

    // 닉네임 변경 (Bearer 토큰 필요)
    @Operation(summary = "닉네임 변경")
    @PatchMapping("/nickname")
    public ApiResponse<NicknameResponse> changeNickname(@AuthenticationPrincipal Long userId,
                                                        @CurrentSecurityContext(expression = "authentication?.details") Long credentialVersion,
                                                        @Valid @RequestBody NicknameUpdateRequest request) {
        return ApiResponse.ok(userService.changeNickname(userId, credentialVersion, request));
    }
}
