package com.solux31th.audiya.domain.setting.repository;

import com.solux31th.audiya.domain.setting.entity.SafetySetting;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SafetySettingRepository extends JpaRepository<SafetySetting, Long> {
  Optional<SafetySetting> findByUser_Id(Long userId);
  boolean existsByUser_Id(Long userId);
}
