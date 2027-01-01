package com.solux31th.audiya.domain.aicall.client;

import com.solux31th.audiya.domain.aicall.entity.AiCallEndReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

// 임시 구현: 로그만 남긴다. 나중에 FastAPI 구현 완료 후 삭제할 파일
// TODO: 내부 API 이슈에서 HTTP 호출 구현으로 교체
@Slf4j
@Component
public class LoggingAiServerClient implements AiServerClient {

    @Override
    public void requestClose(Long aiCallSessionId, AiCallEndReason reason) {
        log.info("AI 서버 종료 요청 (미연동): aiCallSessionId={}, reason={}", aiCallSessionId, reason);
    }
}
