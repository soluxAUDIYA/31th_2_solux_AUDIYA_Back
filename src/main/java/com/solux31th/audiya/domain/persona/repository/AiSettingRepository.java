package com.solux31th.audiya.domain.persona.repository;

import com.solux31th.audiya.domain.persona.entity.AiSetting;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiSettingRepository extends JpaRepository<AiSetting, Long> {
  Optional<AiSetting> findByUser_Id(Long userId);
}
