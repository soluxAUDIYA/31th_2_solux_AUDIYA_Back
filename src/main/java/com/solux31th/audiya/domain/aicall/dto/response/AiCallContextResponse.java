package com.solux31th.audiya.domain.aicall.dto.response;

import com.solux31th.audiya.domain.aicall.port.PersonaProfile;
import com.solux31th.audiya.domain.aicall.port.SafetySnapshot;

// safety는 사용자가 안전 설정을 하지 않았으면 null
public record AiCallContextResponse(
        Long aiCallSessionId,
        PersonaProfile persona,
        String model,
        int maxDurationSeconds,
        SafetySnapshot safety
) {
}
