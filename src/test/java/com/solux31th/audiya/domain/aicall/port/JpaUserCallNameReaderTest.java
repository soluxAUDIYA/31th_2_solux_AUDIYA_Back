package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JpaUserCallNameReaderTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final JpaUserCallNameReader reader = new JpaUserCallNameReader(userRepository);

    @ParameterizedTest
    @CsvSource({
            "김다은, 다은",
            "남궁민수, 민수",
            "선우정아, 정아",
            "김솔, 김솔",
            "남궁민, 남궁민",
            "Kim Daeun, Kim Daeun"
    })
    void 성을_빼고_부른다(String name, String expected) {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(name)));

        assertThat(reader.findFor(1L)).contains(expected);
    }

    @Test
    void 탈퇴한_사용자와_없는_사용자는_비어_있다() {
        User deleted = user("김다은");
        ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.now());
        when(userRepository.findById(1L)).thenReturn(Optional.of(deleted));

        assertThat(reader.findFor(1L)).isEmpty();
        assertThat(reader.findFor(2L)).isEmpty();
    }

    private User user(String name) {
        return User.builder().name(name).nickname("닉네임").password("encoded").phoneNumber("01012345678").build();
    }
}
