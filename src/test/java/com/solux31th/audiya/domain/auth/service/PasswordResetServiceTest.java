package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.PasswordResetRequest;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.redis.RedisKey;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.util.CryptoUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetServiceTest {

    private static final String TOKEN = "reset-token";
    private static final String TOKEN_KEY = RedisKey.resetToken(CryptoUtil.sha256Hex(TOKEN));
    private static final String NEW_PASSWORD = "newPass12!";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final TokenService tokenService = mock(TokenService.class);
    private final LoginAttemptService loginAttemptService = mock(LoginAttemptService.class);

    private PasswordResetService service;
    private User user;

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(valueOps);
        service = new PasswordResetService(userRepository, passwordEncoder, redis, tokenService, loginAttemptService);

        user = User.builder().name("김다은").nickname("daeun").password(passwordEncoder.encode("oldPass12!"))
                .phoneNumber("01012345678").build();
        ReflectionTestUtils.setField(user, "id", 1L);
    }

    @Test
    void 재설정_토큰으로_비밀번호를_바꾸면_새_비밀번호가_저장되고_모든_기기가_로그아웃된다() {
        when(valueOps.getAndDelete(TOKEN_KEY)).thenReturn("1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        service.resetPassword(new PasswordResetRequest(TOKEN, NEW_PASSWORD, NEW_PASSWORD));

        assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();
        assertThat(user.getPasswordChangedAt()).isNotNull();
        verify(tokenService).revokeAllAfterCommit(1L);
        verify(loginAttemptService).clear("01012345678");
    }

    @Test
    void 재설정_토큰은_한_번_쓰면_다시_사용할_수_없다() {
        // GETDEL로 꺼내므로 두 번째 조회에서는 값이 없다
        when(valueOps.getAndDelete(TOKEN_KEY)).thenReturn("1", (String) null);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        PasswordResetRequest request = new PasswordResetRequest(TOKEN, NEW_PASSWORD, NEW_PASSWORD);

        service.resetPassword(request);

        assertThatThrownBy(() -> service.resetPassword(request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.RESET_TOKEN_INVALID);
    }

    @Test
    void 비밀번호_확인이_다르면_토큰을_쓰지_않고_거절한다() {
        assertThatThrownBy(() -> service.resetPassword(new PasswordResetRequest(TOKEN, NEW_PASSWORD, "other12!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.PASSWORD_MISMATCH);
        verify(valueOps, never()).getAndDelete(anyString());
    }

    @Test
    void 토큰_발급_이후_탈퇴한_계정은_재설정할_수_없다() {
        ReflectionTestUtils.setField(user, "deletedAt", LocalDateTime.now());
        when(valueOps.getAndDelete(TOKEN_KEY)).thenReturn("1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.resetPassword(new PasswordResetRequest(TOKEN, NEW_PASSWORD, NEW_PASSWORD)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.RESET_TOKEN_INVALID);
    }
}
