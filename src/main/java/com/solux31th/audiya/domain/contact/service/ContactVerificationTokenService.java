package com.solux31th.audiya.domain.contact.service;

import com.solux31th.audiya.domain.auth.redis.RedisKey;
import com.solux31th.audiya.domain.contact.exception.ContactException;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.util.CryptoUtil;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ContactVerificationTokenService {

  private final StringRedisTemplate redis;

  // 사용자, 전화번호 확인과 삭제를 Redis에서 한 번에 처리함
  // 다른 사용자나 번호로 요청하면 토큰을 삭제 X
  private static final RedisScript<Long> CONSUME_SCRIPT =
    new DefaultRedisScript<>("""
      local value = redis.call('GET', KEYS[1])
      if not value or value ~= ARGV[1] then
          return 0
      end
      redis.call('DEL', KEYS[1])
      return 1
      """, Long.class);

  public void consume(
    Long userId,
    String phoneNumber,
    String verificationToken
  ) {
    if (userId == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }

    if (verificationToken == null || verificationToken.isBlank()) {
      throw new BusinessException(
        ContactException.CONTACT_VERIFICATION_REQUIRED
      );
    }

    String tokenHash = CryptoUtil.sha256Hex(verificationToken);
    String expectedValue = userId + ":" + phoneNumber;

    Long result = redis.execute(
      CONSUME_SCRIPT,
      List.of(RedisKey.contactVerified(tokenHash)),
      expectedValue
    );

    if (!Long.valueOf(1L).equals(result)) {
      throw new BusinessException(
        ContactException.CONTACT_VERIFICATION_INVALID
      );
    }
  }
}