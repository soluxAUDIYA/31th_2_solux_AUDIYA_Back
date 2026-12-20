package com.solux31th.audiya.domain.setting.entity;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "safety_setting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SafetySetting extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "safety_setting_id")
  private Long id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, unique = true)
  private User user;

  @Column(name = "sos_message", nullable = false, length = 30)
  private String sosMessage;

  @Column(name = "safe_message", nullable = false, length = 30)
  private String safeMessage;

  @Column(name = "scream_sensitivity", nullable = false)
  private int screamSensitivity;

  @Column(name = "anomaly_sensitivity", nullable = false)
  private int anomalySensitivity;

  @Column(name = "is_completed", nullable = false)
  private boolean completed;

  public SafetySetting(User user, String sosMessage, String safeMessage,
      int screamSensitivity, int anomalySensitivity) {
    this.user = user;
    update(sosMessage, safeMessage, screamSensitivity, anomalySensitivity);
  }

  public void update(String sosMessage, String safeMessage,
      int screamSensitivity, int anomalySensitivity) {
    this.sosMessage = sosMessage;
    this.safeMessage = safeMessage;
    this.screamSensitivity = screamSensitivity;
    this.anomalySensitivity = anomalySensitivity;
    this.completed = true;
  }
}
