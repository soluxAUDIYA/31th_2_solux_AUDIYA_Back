package com.solux31th.audiya.domain.persona.dto.response;

public record AiPersonaResponse(Long personaId, String defaultName, String name,
  String description, String prompt, String imageUrl, String voice) {}
