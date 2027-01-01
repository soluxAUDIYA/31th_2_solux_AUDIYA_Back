package com.solux31th.audiya.domain.aicall.port;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

// auth 도메인의 사용자 이름에서 성을 뺀 이름을 만든다
@Component
@RequiredArgsConstructor
public class JpaUserCallNameReader implements UserCallNameReader {

    private static final Pattern KOREAN_NAME = Pattern.compile("[가-힣]{3,4}");
    private static final Set<String> TWO_LETTER_SURNAMES =
            Set.of("남궁", "선우", "황보", "제갈", "사공", "서문", "독고", "동방");

    private final UserRepository userRepository;

    @Override
    public Optional<String> findFor(Long userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getDeletedAt() == null)
                .map(User::getName)
                .map(JpaUserCallNameReader::withoutSurname);
    }

    // 성을 확실히 구분하기 어려운 이름(두 글자, 영문, 공백 포함 등)은 그대로 쓴다
    static String withoutSurname(String name) {
        if (!KOREAN_NAME.matcher(name).matches()) {
            return name;
        }
        int surnameLength = TWO_LETTER_SURNAMES.contains(name.substring(0, 2)) ? 2 : 1;
        // 남은 이름이 한 글자면 부르기 어색하므로 그대로 쓴다
        return name.length() - surnameLength >= 2 ? name.substring(surnameLength) : name;
    }
}
