package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;

// Spring이 AI 서버(FastAPI) 호출
public interface AiServerClient {

    // 진행 중인 통화의 종료를 요청한다
    void requestClose(Long aiCallSessionId, AiCallEndReason reason);
}
