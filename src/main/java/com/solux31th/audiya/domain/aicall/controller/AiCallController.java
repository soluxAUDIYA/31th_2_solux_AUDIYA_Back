package com.solux31th.audiya.domain.aicall.controller;

import com.solux31th.audiya.domain.aicall.dto.request.AiCallEndRequest;
import com.solux31th.audiya.domain.aicall.dto.request.AiCallStartRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallEndResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallStartResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallStatusResponse;
import com.solux31th.audiya.domain.aicall.service.AiCallService;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "AI 통화", description = "AI 통화 세션 API")
@RestController
@RequestMapping("/ai-calls")
@RequiredArgsConstructor
public class AiCallController {

    private final AiCallService aiCallService;

    // AI 통화 시작
    @Operation(summary = "AI 통화 시작", description = "통화 세션을 만들고 60초짜리 접속 티켓을 발급. 재연결할 때도 같은 API를 호출")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AiCallStartResponse> start(@AuthenticationPrincipal Long userId,
                                                  @Valid @RequestBody AiCallStartRequest request) {
        return ApiResponse.of(SuccessCode.CREATED, aiCallService.start(userId, request));
    }

    // AI 통화 종료
    @Operation(summary = "AI 통화 종료", description = "reason은 USER_END 또는 DISCONNECTED. 이미 종료된 통화도 200으로 응답")
    @PostMapping("/{aiCallSessionId}/end")
    public ApiResponse<AiCallEndResponse> end(@AuthenticationPrincipal Long userId,
                                              @PathVariable Long aiCallSessionId,
                                              @Valid @RequestBody AiCallEndRequest request) {
        return ApiResponse.ok(aiCallService.end(userId, aiCallSessionId, request));
    }

    // AI 통화 상태 조회
    @Operation(summary = "AI 통화 상태 조회")
    @GetMapping("/{aiCallSessionId}")
    public ApiResponse<AiCallStatusResponse> getStatus(@AuthenticationPrincipal Long userId,
                                                       @PathVariable Long aiCallSessionId) {
        return ApiResponse.ok(aiCallService.getStatus(userId, aiCallSessionId));
    }
}
