package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.PasswordResetRequest;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.redis.RedisKey;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.util.CryptoUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 비밀번호 재설정 (로그인하지 않은 상태, 재설정 토큰 사용)
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private final TokenService tokenService;
    private final LoginAttemptService loginAttemptService;

    @Transactional
    public void resetPassword(PasswordResetRequest request) {
        // 확인 입력이 틀린 경우는 토큰을 쓰기 전에 거절한다 (오타로 토큰이 사라지지 않게 한다)
        if (!request.newPassword().equals(request.newPasswordConfirm())) {
            throw new BusinessException(AuthErrorCode.PASSWORD_MISMATCH);
        }

        // 조회와 삭제를 한 번에 처리해서 같은 토큰으로 동시에 요청해도 한 번만 통과한다 (1회용)
        String userId = redis.opsForValue().getAndDelete(RedisKey.resetToken(CryptoUtil.sha256Hex(request.resetToken())));
        if (userId == null) {
            throw new BusinessException(AuthErrorCode.RESET_TOKEN_INVALID);
        }

        // 토큰 발급 이후에 탈퇴한 경우
        User user = userRepository.findById(Long.valueOf(userId))
                .filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.RESET_TOKEN_INVALID));

        user.changePassword(passwordEncoder.encode(request.newPassword()));

        // 모든 기기에서 로그아웃시키고, 이전 비밀번호로 쌓인 로그인 실패 잠금도 풀어준다
        tokenService.revokeAllAfterCommit(user.getId());
        loginAttemptService.clear(user.getPhoneNumber());
    }
}
