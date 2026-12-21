package com.solux31th.audiya.domain.aicall.dto.response;

import com.solux31th.audiya.domain.aicall.entity.AiCallSession;
import com.solux31th.audiya.domain.aicall.entity.AiCallStatus;

public record AiCallEndResponse(Long aiCallSessionId, AiCallStatus status) {

    public static AiCallEndResponse from(AiCallSession session) {
        return new AiCallEndResponse(session.getId(), session.getStatus());
    }
}
