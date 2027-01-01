package com.solux31th.audiya.domain.persona.dto.response;

public record AiSettingResponse(Long personaId, String name,
  String description, String introLine, String imageUrl, String voice) {}
