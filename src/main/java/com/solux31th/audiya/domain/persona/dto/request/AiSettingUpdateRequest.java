package com.solux31th.audiya.domain.persona.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AiSettingUpdateRequest(@NotNull @Positive Long personaId) {}
