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
  @Column(name = "intro_line", nullable = false)
  private String introLine;
  @Column(name = "voice", nullable = false, length = 30)
  private String voice;
  @Column(name = "image_url", length = 1000)
  private String imageUrl;

  public AiPersona(Long id, String defaultName, String description, String introLine, String imageUrl,
      String voice) {
    this.id = id;
    this.defaultName = defaultName;
    this.description = description;
    this.introLine = introLine;
    this.imageUrl = imageUrl;
    this.voice = voice;
  }
}
