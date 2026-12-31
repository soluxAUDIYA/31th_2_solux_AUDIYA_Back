package com.solux31th.audiya.domain.persona.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PersonaNameUpdateRequest(@NotBlank @Size(max = 50) String name) {
  public PersonaNameUpdateRequest {
    name = name == null ? null : name.strip();
  }
}
