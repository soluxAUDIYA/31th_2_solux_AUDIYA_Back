package com.solux31th.audiya.domain.aicall.port;

// port는 AI 통화가 다른 도메인(페르소나)의 정보를 가져오는 창구.
// client와 구조는 같은데, client는 외부 서버를 호출하고 port는 우리 서버 안의 다른 도메인을 조회

// 사용자의 페르소나 조회
public interface AiPersonaReader {

    // 사용자가 고른 페르소나. 설정이 없으면 기본 페르소나를 돌려준다
    PersonaSnapshot findPersonaFor(Long userId);

    // 통화에 저장한 페르소나의 설정. 이름은 사용자가 바꾼 이름을 쓴다
    PersonaProfile findProfile(Long userId, Long aiPersonaId);
}
