package com.solux31th.audiya.domain.aicall.controller;

import com.solux31th.audiya.domain.aicall.dto.request.AiCallCompleteRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallContextResponse;
import com.solux31th.audiya.domain.aicall.dto.response.AiCallEndResponse;
import com.solux31th.audiya.domain.aicall.service.AiCallInternalService;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.security.InternalApiKeyFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// AI 서버(FastAPI)만 호출하는 API. 인증은 InternalApiKeyFilter가 한다
@Tag(name = "AI 통화 (내부)")
@RestController
@RequestMapping("/internal/ai-calls")
@RequiredArgsConstructor
public class InternalAiCallController {

    private final AiCallInternalService aiCallInternalService;

    @Operation(summary = "통화 설정 조회")
    @Parameter(name = InternalApiKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @GetMapping("/{aiCallSessionId}/context")
    public ApiResponse<AiCallContextResponse> getContext(@PathVariable Long aiCallSessionId) {
        return ApiResponse.ok(aiCallInternalService.getContext(aiCallSessionId));
    }

    @Operation(summary = "통화 종료 결과, 사용량 보고")
    @Parameter(name = InternalApiKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @PostMapping("/{aiCallSessionId}/complete")
    public ApiResponse<AiCallEndResponse> complete(@PathVariable Long aiCallSessionId,
                                                   @Valid @RequestBody AiCallCompleteRequest request) {
        return ApiResponse.ok(aiCallInternalService.complete(aiCallSessionId, request));
    }
}
