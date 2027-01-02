package com.solux31th.audiya.domain.aicall.dto.response;

import com.solux31th.audiya.domain.aicall.port.PersonaProfile;
import com.solux31th.audiya.domain.aicall.port.SafetySnapshot;

// tripId는 AI 서버가 위험 감지를 보낼 때 쓴다. userName은 통화에서 사용자를 부를 이름(성 제외)
// safety는 사용자가 안전 설정을 하지 않았으면 null
public record AiCallContextResponse(
        Long aiCallSessionId,
        Long tripId,
        String userName,
        PersonaProfile persona,
        String model,
        int maxDurationSeconds,
        SafetySnapshot safety
) {
}
