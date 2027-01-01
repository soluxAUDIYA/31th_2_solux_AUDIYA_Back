package com.solux31th.audiya.domain.setting.controller;

import com.solux31th.audiya.domain.setting.dto.request.SafetySettingCreateRequest;
import com.solux31th.audiya.domain.setting.dto.request.SafetySettingUpdateRequest;
import com.solux31th.audiya.domain.setting.dto.response.SafetySettingCreateResponse;
import com.solux31th.audiya.domain.setting.dto.response.SafetySettingResponse;
import com.solux31th.audiya.domain.setting.dto.response.SafetySettingUpdateResponse;
import com.solux31th.audiya.domain.setting.service.SettingService;
import com.solux31th.audiya.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/settings/safety")
@Tag(name = "안전 설정", description = "안전 문구 및 AI 민감도 설정 API")
public class SettingController {

  private final SettingService settingService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "안전 문구 최초 등록")
  public ApiResponse<SafetySettingCreateResponse> createSafetySetting(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
    @Valid @RequestBody SafetySettingCreateRequest request
  ) {
    SafetySettingCreateResponse response = settingService.create(userId, request);
    return new ApiResponse<>(true, "CREATED", "안전 문구 설정 완료", response, null);
  }

  @GetMapping
  @Operation(summary = "안전 설정 조회")
  public ApiResponse<SafetySettingResponse> getSafetySetting(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId
  ) {
    SafetySettingResponse response = settingService.get(userId);
    return new ApiResponse<>(true, "OK", "안전 설정 조회 성공", response, null);
  }

  @PutMapping
  @Operation(summary = "안전 설정 수정", description = "안전 문구 두 개와 민감도 두 개를 모두 전달합니다.")
  public ApiResponse<SafetySettingUpdateResponse> updateSafetySetting(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
    @Valid @RequestBody SafetySettingUpdateRequest request
  ) {
    SafetySettingUpdateResponse response = settingService.update(userId, request);
    return new ApiResponse<>(true, "OK", "안전 설정 수정 완료", response, null);
  }
}
