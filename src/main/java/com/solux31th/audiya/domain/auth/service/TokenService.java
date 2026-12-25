package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.response.AuthTokenResponse;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.redis.RedisKey;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.security.JwtProvider;
import com.solux31th.audiya.global.util.CryptoUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

// access 토큰과 refresh 토큰 발급, 재발급, 폐기
// - access: JWT, 30분
// - refresh: 무작위 문자열. 원문 대신 해시를 Redis에 저장하고, 기기(deviceId)마다 하나만 둔다
// - 두 토큰 모두 발급 당시 비밀번호 버전을 함께 기록한다. 비밀번호가 바뀌면 버전이 달라져서 이전 토큰은 쓸 수 없다
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService {

    // 로그인 유지를 켰을 때 14일, 껐을 때 1일 (가입 직후는 14일)
    private static final Duration REFRESH_TTL_KEEP = Duration.ofDays(14);
    private static final Duration REFRESH_TTL_SHORT = Duration.ofDays(1);

    private static final String FIELD_TOKEN_HASH = "tokenHash";
    private static final String FIELD_KEEP_LOGGED_IN = "keepLoggedIn";
    private static final String FIELD_VERSION = "ver";

    // 저장된 해시와 비교해서 같을 때만 새 해시로 바꾸고 만료 시간을 다시 건다 (확인과 교체를 한 번에 처리한다)
    // 해시가 다르면 키를 건드리지 않고 0. 그 사이 같은 기기에서 새로 로그인해 저장된 키를 지우지 않기 위해서다
    // 해시는 같은데 비밀번호 버전이 지금 값과 다르면 이전 비밀번호로 받은 토큰이므로 지우고 0
    // ARGV[1]: 기존 해시, ARGV[2]: 새 해시, ARGV[3]: 유효시간(밀리초), ARGV[4]: 지금 비밀번호 버전
    private static final DefaultRedisScript<Long> ROTATE_SCRIPT = new DefaultRedisScript<>("""
            local stored = redis.call('HGET', KEYS[1], 'tokenHash')
            if not stored then
                return 0
            end
            if stored ~= ARGV[1] then
                return 0
            end
            local version = redis.call('HGET', KEYS[1], 'ver') or '0'
            if version ~= ARGV[4] then
                redis.call('DEL', KEYS[1])
                return 0
            end
            redis.call('HSET', KEYS[1], 'tokenHash', ARGV[2])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return 1
            """, Long.class);

    // 비밀번호 버전이 ARGV[1]보다 작은 키만 지운다 (ver가 없는 이전 키는 0으로 본다)
    // 비밀번호를 바꾼 뒤 새 비밀번호로 로그인한 기기의 키는 남긴다. 정리가 늦게 실행돼서 그 사이 비밀번호가 한 번 더 바뀌었어도,
    // 더 최신 버전으로 로그인한 키는 지우지 않는다
    // 확인과 삭제를 한 번에 처리해서, 확인한 뒤 새 로그인이 같은 키를 덮어쓴 경우에도 그 키를 지우지 않는다
    private static final DefaultRedisScript<Long> REVOKE_OLD_VERSION_SCRIPT = new DefaultRedisScript<>("""
            local deleted = 0
            for _, key in ipairs(KEYS) do
                local version = redis.call('HGET', key, 'ver') or '0'
                if tonumber(version) < tonumber(ARGV[1]) then
                    deleted = deleted + redis.call('DEL', key)
                end
            end
            return deleted
            """, Long.class);

    // 해시, 로그인 유지 여부, 비밀번호 버전, 만료 시간을 한 번에 저장한다
    private static final DefaultRedisScript<Long> ISSUE_SCRIPT = new DefaultRedisScript<>("""
        redis.call('HSET', KEYS[1], 'tokenHash', ARGV[1], 'keepLoggedIn', ARGV[2], 'ver', ARGV[4])
        redis.call('PEXPIRE', KEYS[1], ARGV[3])
        return 1
        """, Long.class);

    private final JwtProvider jwtProvider;
    private final StringRedisTemplate redis;

    // 새 토큰 발급 (가입, 로그인)
    public AuthTokenResponse issueTokens(User user, String deviceId, boolean keepLoggedIn) {
        Duration refreshTtl = keepLoggedIn ? REFRESH_TTL_KEEP : REFRESH_TTL_SHORT;
        String refreshToken = newRefreshToken(user.getId());

        // 같은 기기에서 다시 로그인하면 이전 refresh 토큰은 덮어써서 무효가 된다
        String key = RedisKey.refresh(user.getId(), deviceId);
        redis.execute(ISSUE_SCRIPT, List.of(key),
                CryptoUtil.sha256Hex(refreshToken),
                String.valueOf(keepLoggedIn),
                String.valueOf(refreshTtl.toMillis()),
                String.valueOf(user.getCredentialVersion()));

        return toResponse(user, refreshToken, refreshTtl);
    }

    // refresh 토큰 앞부분의 userId를 꺼낸다. 형식이 맞지 않으면 유효하지 않은 토큰으로 처리한다
    public Long extractUserId(String refreshToken) {
        int dot = refreshToken.indexOf('.');
        if (dot <= 0) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }
        try {
            return Long.parseLong(refreshToken.substring(0, dot));
        } catch (NumberFormatException e) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }
    }

    // 토큰 재발급. 기존 refresh 토큰은 새 토큰으로 교체되어 한 번만 쓸 수 있다 (rotation)
    public AuthTokenResponse rotate(User user, String deviceId, String oldRefreshToken) {
        String key = RedisKey.refresh(user.getId(), deviceId);

        // 처음 로그인할 때 정한 로그인 유지 여부를 그대로 따른다
        Object keep = redis.opsForHash().get(key, FIELD_KEEP_LOGGED_IN);
        if (keep == null) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }
        Duration refreshTtl = Boolean.parseBoolean(keep.toString()) ? REFRESH_TTL_KEEP : REFRESH_TTL_SHORT;

        String newRefreshToken = newRefreshToken(user.getId());
        Long result = redis.execute(ROTATE_SCRIPT,
                List.of(key),
                CryptoUtil.sha256Hex(oldRefreshToken),
                CryptoUtil.sha256Hex(newRefreshToken),
                String.valueOf(refreshTtl.toMillis()),
                String.valueOf(user.getCredentialVersion()));
        if (result == null || result != 1L) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        return toResponse(user, newRefreshToken, refreshTtl);
    }

    // 해당 기기의 refresh 토큰 삭제 (이미 없어도 성공)
    public void revoke(Long userId, String deviceId) {
        redis.delete(RedisKey.refresh(userId, deviceId));
    }

    // 이 사용자의 기기 refresh 토큰 중 지금 비밀번호 버전이 아닌 것을 삭제한다 (비밀번호 변경, 재설정)
    // KEYS는 Redis 전체를 막으므로 SCAN으로 나눠서 찾는다
    public void revokeAll(Long userId, long currentVersion) {
        ScanOptions options = ScanOptions.scanOptions()
                .match(RedisKey.refreshPattern(userId))
                .count(100)
                .build();
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redis.scan(options)) {
            cursor.forEachRemaining(keys::add);
        }
        if (!keys.isEmpty()) {
            redis.execute(REVOKE_OLD_VERSION_SCRIPT, keys, String.valueOf(currentVersion));
        }
    }

    // 트랜잭션이 커밋된 뒤에 이전 비밀번호로 받은 refresh 토큰을 모두 삭제한다 (currentVersion: 변경 후 버전)
    // 정리 목적이다. 삭제가 실패하거나 진행 중이던 로그인이 토큰을 새로 저장해도, 버전이 달라서 재발급에서 거절된다
    public void revokeAllAfterCommit(Long userId, long currentVersion) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    revokeAll(userId, currentVersion);
                } catch (Exception e) {
                    // 비밀번호는 이미 바뀌었으므로 응답은 성공으로 둔다. 남은 토큰은 버전이 달라서 재발급에 쓸 수 없다
                    log.error("비밀번호 변경 후 refresh 토큰 삭제에 실패했습니다. userId={}", userId, e);
                }
            }
        });
    }

    // refresh 토큰 앞에 userId를 붙인다. 재발급 요청에는 userId가 없어서, 이 값으로 Redis 키를 찾기 위해서다
    private String newRefreshToken(Long userId) {
        return userId + "." + CryptoUtil.randomToken();
    }

    private AuthTokenResponse toResponse(User user, String refreshToken, Duration refreshTtl) {
        return new AuthTokenResponse(
                user.getId(),
                jwtProvider.createAccessToken(user.getId(), user.getCredentialVersion()),
                jwtProvider.getAccessTokenTtlSeconds(),
                refreshToken,
                refreshTtl.toSeconds(),
                new AuthTokenResponse.UserSummary(user.getNickname(), user.isOnboardingCompleted()));
    }
}