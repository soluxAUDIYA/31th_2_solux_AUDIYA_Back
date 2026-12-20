package com.solux31th.audiya.domain.persona.entity;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "persona_name", uniqueConstraints =
  @UniqueConstraint(name = "uk_persona_name_user_persona", columnNames = {"user_id", "ai_persona_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PersonaName extends BaseTimeEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "persona_name_id")
  private Long id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "ai_persona_id", nullable = false)
  private AiPersona persona;
  @Column(nullable = false, length = 50)
  private String name;

  public PersonaName(User user, AiPersona persona, String name) {
    this.user = user;
    this.persona = persona;
    this.name = name;
  }

  public void rename(String name) {
    this.name = name;
  }
}
