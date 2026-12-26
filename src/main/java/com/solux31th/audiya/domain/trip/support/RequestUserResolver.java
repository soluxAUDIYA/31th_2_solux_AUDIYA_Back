package com.solux31th.audiya.domain.trip.support;

import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

// Trip·Route 컨트롤러가 공통으로 쓰는 사용자 ID 확인
// 인증된 사용자 ID를 우선 사용한다. 인증 정보가 없으면 local 프로필에서만 테스트 헤더(X-User-Id)를 허용한다.
// TODO: SecurityConfig에서 /trips/** 등이 authenticated()로 바뀌면 테스트 헤더 처리를 제거한다.
@Component
@RequiredArgsConstructor
public class RequestUserResolver {

    public static final String TEST_USER_ID_HEADER = "X-User-Id";

    private final Environment environment;

    public Long resolve(Long principalUserId, Long testUserId) {
        if (principalUserId != null) {
            return principalUserId;
        }
        if (testUserId != null && environment.matchesProfiles("local")) {
            return testUserId;
        }
        throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
}
