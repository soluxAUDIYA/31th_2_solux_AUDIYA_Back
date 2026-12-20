package com.solux31th.audiya.domain.setting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

public record SafetySettingUpdateResponse(
  @JsonProperty("safety_setting_id") Long safetySettingId,
  @JsonProperty("is_completed") boolean completed,
  @JsonProperty("updated_at") OffsetDateTime updatedAt
) {}
