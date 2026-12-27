package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.NicknameUpdateRequest;
import com.solux31th.audiya.domain.auth.dto.response.UserMeResponse;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService service = new UserService(userRepository);
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().name("김다은").nickname("다은").password("encoded")
                .phoneNumber("01012345678").build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
    }

    @Test
    void 내_이름과_닉네임을_조회한다() {
        assertThat(service.getMe(1L, 0L)).isEqualTo(new UserMeResponse("김다은", "다은"));
    }

    @Test
    void 닉네임을_변경하면_조회에_반영된다() {
        assertThat(service.changeNickname(1L, 0L, new NicknameUpdateRequest("새닉네임")).nickname()).isEqualTo("새닉네임");
        // 행을 잠그는 조회를 써야 한다
        verify(userRepository).findByIdForUpdate(1L);
        assertThat(service.getMe(1L, 0L).nickname()).isEqualTo("새닉네임");
    }

    @Test
    void 탈퇴한_사용자는_거절한다() {
        ReflectionTestUtils.setField(user, "deletedAt", LocalDateTime.now());

        assertThatThrownBy(() -> service.getMe(1L, 0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.UNAUTHORIZED));
        assertThatThrownBy(() -> service.changeNickname(1L, 0L, new NicknameUpdateRequest("새닉네임")))
                .isInstanceOf(BusinessException.class);
        assertThat(user.getNickname()).isEqualTo("다은");
    }

    @Test
    void 비밀번호가_바뀌기_전의_토큰은_거절한다() {
        user.changePassword("new-encoded");

        assertThatThrownBy(() -> service.getMe(1L, 0L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.UNAUTHORIZED));
        assertThatThrownBy(() -> service.changeNickname(1L, 0L, new NicknameUpdateRequest("새닉네임")))
                .isInstanceOf(BusinessException.class);
        assertThat(user.getNickname()).isEqualTo("다은");
    }
}
