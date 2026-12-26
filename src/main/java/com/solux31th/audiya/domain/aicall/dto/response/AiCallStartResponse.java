package com.solux31th.audiya.domain.aicall.dto.response;

// 앱은 wsUrl에 ?ticket=을 붙여 AI 서버에 접속한다
public record AiCallStartResponse(
        Long aiCallSessionId,
        Persona persona,
        String wsUrl,
        String ticket,
        long ticketExpiresInSeconds,
        int maxDurationSeconds
) {
    public record Persona(Long aiPersonaId, String name) {
    }
}
