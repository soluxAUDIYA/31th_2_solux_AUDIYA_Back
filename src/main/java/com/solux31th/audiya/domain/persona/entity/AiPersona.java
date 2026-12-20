package com.solux31th.audiya.domain.persona.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ai_persona")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiPersona {
  @Id
  @Column(name = "ai_persona_id")
  private Long id;
  @Column(name = "default_name", nullable = false, length = 50)
  private String defaultName;
  @Column(nullable = false)
  private String description;
  @Column(nullable = false)
  private String prompt;
  @Column(name = "image_url", length = 1000)
  private String imageUrl;

  public AiPersona(Long id, String defaultName, String description, String prompt, String imageUrl) {
    this.id = id;
    this.defaultName = defaultName;
    this.description = description;
    this.prompt = prompt;
    this.imageUrl = imageUrl;
  }
}
