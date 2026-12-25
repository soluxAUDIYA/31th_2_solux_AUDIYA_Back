package com.solux31th.audiya.domain.setting.dto.response;

import java.time.OffsetDateTime;

public record SafetySettingUpdateResponse(
  Long safetySettingId,
  boolean isCompleted,
  OffsetDateTime updatedAt
) {}
