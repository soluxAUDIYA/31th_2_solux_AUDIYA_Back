package com.solux31th.audiya.domain.persona.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PersonaSelectionResponse(Long personaId, String name,
  @JsonProperty("isSelected") boolean selected, String voice) {}
