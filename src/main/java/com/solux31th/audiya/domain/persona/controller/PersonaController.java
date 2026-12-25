package com.solux31th.audiya.domain.persona.controller;

import com.solux31th.audiya.domain.persona.dto.request.AiSettingUpdateRequest;
import com.solux31th.audiya.domain.persona.dto.request.PersonaNameUpdateRequest;
import com.solux31th.audiya.domain.persona.dto.response.*;
import com.solux31th.audiya.domain.persona.service.PersonaService;
import com.solux31th.audiya.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/personas")
@Tag(name = "AI 페르소나", description = "사용자별 이름 및 선택 설정")
public class PersonaController {
  private final PersonaService personaService;

  @GetMapping
  @Operation(summary = "페르소나 목록 조회")
  public ApiResponse<PersonaListResponse> getPersonas(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId
  ) {
    return new ApiResponse<>(true, "OK", "페르소나 목록 조회 성공",
      personaService.getPersonas(userId), null);
  }

  @GetMapping("/me")
  @Operation(summary = "현재 선택한 페르소나 조회", description = "최초 선택 전에는 민지를 반환합니다.")
  public ApiResponse<AiSettingResponse> getSelectedPersona(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId
  ) {
    return new ApiResponse<>(true, "OK", "사용자 페르소나 조회 성공",
      personaService.getSelectedPersona(userId), null);
  }

  @PatchMapping("/{personaId}/name")
  @Operation(summary = "페르소나 이름 수정", description = "선택 여부와 관계없이 이름 설정만 변경합니다.")
  public ApiResponse<PersonaNameResponse> updateName(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
    @PathVariable("personaId") Long personaId,
    @Valid @RequestBody PersonaNameUpdateRequest request
  ) {
    return new ApiResponse<>(true, "OK", "페르소나 이름이 변경되었습니다.",
      personaService.updateName(userId, personaId, request.name()), null);
  }

  @PutMapping("/me/selection")
  @Operation(summary = "페르소나 선택 및 즉시 적용")
  public ApiResponse<PersonaSelectionResponse> selectPersona(
    @Parameter(hidden = true) @AuthenticationPrincipal Long userId,
    @Valid @RequestBody AiSettingUpdateRequest request
  ) {
    return new ApiResponse<>(true, "OK", "페르소나가 적용되었습니다.",
      personaService.selectPersona(userId, request.personaId()), null);
  }
}
