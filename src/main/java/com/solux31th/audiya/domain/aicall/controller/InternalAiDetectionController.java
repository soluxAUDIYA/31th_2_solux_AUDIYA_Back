package com.solux31th.audiya.domain.aicall.controller;

import com.solux31th.audiya.domain.aicall.dto.request.AiDetectionRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiDetectionResponse;
import com.solux31th.audiya.domain.aicall.service.AiDetectionService;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.security.InternalApiKeyFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// AI 서버(FastAPI)만 호출하는 API. 인증은 InternalApiKeyFilter가 한다
@Tag(name = "AI 위험 감지 (내부)")
@RestController
@RequiredArgsConstructor
public class InternalAiDetectionController {

    private final AiDetectionService aiDetectionService;

    @Operation(summary = "위험 감지 결과 수신")
    @Parameter(name = InternalApiKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @PostMapping("/internal/ai-detections")
    public ApiResponse<AiDetectionResponse> receive(@Valid @RequestBody AiDetectionRequest request) {
        return ApiResponse.ok(aiDetectionService.receive(request));
    }
}
