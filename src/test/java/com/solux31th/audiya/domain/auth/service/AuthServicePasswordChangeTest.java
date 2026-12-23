package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.PasswordChangeRequest;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServicePasswordChangeTest {

    private static final String CURRENT = "oldPass12!";
    private static final String NEW_PASSWORD = "newPass12!";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final TokenService tokenService = mock(TokenService.class);
    private final LoginAttemptService loginAttemptService = mock(LoginAttemptService.class);

    private AuthService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, mock(StringRedisTemplate.class),
                tokenService, loginAttemptService);

        user = User.builder().name("김다은").nickname("daeun").password(passwordEncoder.encode(CURRENT))
                .phoneNumber("01012345678").build();
        ReflectionTestUtils.setField(user, "id", 1L);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
    }

    @Test
    void 현재_비밀번호가_맞으면_변경하고_모든_기기를_로그아웃한다() {
        service.changePassword(1L, new PasswordChangeRequest(CURRENT, NEW_PASSWORD, NEW_PASSWORD));

        assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPassword())).isTrue();
        assertThat(user.getPasswordChangedAt()).isNotNull();
        // 버전이 올라가서 이전에 발급한 토큰이 모두 무효가 된다
        assertThat(user.getCredentialVersion()).isEqualTo(1L);
        verify(tokenService).revokeAllAfterCommit(1L, 1L);
        verify(loginAttemptService).clear("01012345678");
    }

    @Test
    void 현재_비밀번호가_틀리면_CURRENT_PASSWORD_MISMATCH() {
        assertThatThrownBy(() -> service.changePassword(1L,
                new PasswordChangeRequest("wrongPass1!", NEW_PASSWORD, NEW_PASSWORD)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.CURRENT_PASSWORD_MISMATCH);
        verify(tokenService, never()).revokeAllAfterCommit(anyLong(), anyLong());
        // 틀리면 로그인과 같은 실패 횟수에 쌓인다
        verify(loginAttemptService).recordFailure("01012345678");
        assertThat(user.getCredentialVersion()).isZero();
    }

    @Test
    void 실패_횟수를_넘긴_계정은_현재_비밀번호를_확인하지_않고_거절한다() {
        doThrow(new BusinessException(AuthErrorCode.LOGIN_ATTEMPTS_EXCEEDED))
                .when(loginAttemptService).checkNotLocked("01012345678");

        assertThatThrownBy(() -> service.changePassword(1L, new PasswordChangeRequest(CURRENT, NEW_PASSWORD, NEW_PASSWORD)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.LOGIN_ATTEMPTS_EXCEEDED);
        assertThat(passwordEncoder.matches(CURRENT, user.getPassword())).isTrue();
        verify(loginAttemptService, never()).recordFailure(anyString());
    }

    @Test
    void 새_비밀번호가_현재와_같으면_PASSWORD_SAME_AS_CURRENT() {
        assertThatThrownBy(() -> service.changePassword(1L, new PasswordChangeRequest(CURRENT, CURRENT, CURRENT)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.PASSWORD_SAME_AS_CURRENT);
    }

    @Test
    void 새_비밀번호_확인이_다르면_PASSWORD_MISMATCH() {
        assertThatThrownBy(() -> service.changePassword(1L,
                new PasswordChangeRequest(CURRENT, NEW_PASSWORD, "other12!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.PASSWORD_MISMATCH);
    }
}
