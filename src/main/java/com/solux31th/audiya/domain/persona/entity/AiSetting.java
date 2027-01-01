package com.solux31th.audiya.domain.persona.entity;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ai_setting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiSetting extends BaseTimeEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "ai_setting_id")
  private Long id;
  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, unique = true)
  private User user;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "ai_persona_id", nullable = false)
  private AiPersona persona;

  public AiSetting(User user, AiPersona persona) {
    this.user = user;
    this.persona = persona;
  }

  public void select(AiPersona persona) {
    this.persona = persona;
  }
}
