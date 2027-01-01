package com.solux31th.audiya.domain.aicall.port;

import java.util.Optional;

// 통화에서 사용자를 부를 이름 조회
public interface UserCallNameReader {

    // 탈퇴했거나 없는 사용자면 비어 있다
    Optional<String> findFor(Long userId);
}
