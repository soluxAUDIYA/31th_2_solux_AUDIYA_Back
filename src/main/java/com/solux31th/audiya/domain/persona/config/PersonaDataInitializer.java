package com.solux31th.audiya.domain.persona.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** MySQL 초기 데이터 */
@Component
@RequiredArgsConstructor
public class PersonaDataInitializer implements ApplicationRunner {
  private final JdbcTemplate jdbcTemplate;

  @Override
  public void run(ApplicationArguments args) {
    insert(1L, "민지", "다정하게 곁을 지키는 친구", "집 갈 때까지 나랑 수다 떨자", "coral");
    insert(2L, "아빠", "단호하고 무게감 있는 수호자", "우리 딸 안전은 내가 책임져", "ash");
    insert(3L, "건호", "내 편이 되어주는 든든한 남자친구", "늦었네, 오늘도 같이 가자", "echo");
  }

  private void insert(Long id, String name, String description, String introLine, String voice) {
    // 기존 페르소나의 공통 정보는 코드 기준으로 갱신한다.
    // image_url은 갱신 대상에서 제외해 DB에 등록한 실제 이미지 주소를 유지한다.
    // 실제 이미지 URL이 제공되기 전에는 null을 반환
    jdbcTemplate.update("""
      INSERT INTO ai_persona (ai_persona_id, default_name, description, intro_line, image_url, voice)
      VALUES (?, ?, ?, ?, NULL, ?)
      ON DUPLICATE KEY UPDATE
        default_name = ?,
        description = ?,
        intro_line = ?,
        voice = ?
      """, id, name, description, introLine, voice, name, description, introLine, voice);
  }
}
