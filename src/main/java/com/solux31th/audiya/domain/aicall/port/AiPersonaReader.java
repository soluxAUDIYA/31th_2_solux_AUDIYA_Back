package com.solux31th.audiya.domain.aicall.port;

// 사용자의 페르소나 조회
public interface AiPersonaReader {

    // 사용자가 고른 페르소나. 설정이 없으면 기본 페르소나를 돌려준다
    PersonaSnapshot findPersonaFor(Long userId);
}
