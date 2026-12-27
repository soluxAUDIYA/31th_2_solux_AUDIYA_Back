package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.NicknameUpdateRequest;
import com.solux31th.audiya.domain.auth.dto.response.NicknameResponse;
import com.solux31th.audiya.domain.auth.dto.response.UserMeResponse;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserMeResponse getMe(Long userId, Long credentialVersion) {
        User user = requireCurrent(userRepository.findById(userId), credentialVersion);
        return new UserMeResponse(user.getName(), user.getNickname());
    }

    @Transactional
    public NicknameResponse changeNickname(Long userId, Long credentialVersion, NicknameUpdateRequest request) {
        // 행을 잠근다. 수정하면 모든 컬럼을 다시 저장하므로, 동시에 바뀐 비밀번호를 이전 값으로 덮어쓰지 않게 한다
        User user = requireCurrent(userRepository.findByIdForUpdate(userId), credentialVersion);
        user.changeNickname(request.nickname());
        return new NicknameResponse(user.getNickname());
    }

    // 필터를 통과한 뒤에 탈퇴했거나 비밀번호가 바뀌었을 수 있으므로, 읽은 계정을 다시 확인한다
    private User requireCurrent(Optional<User> user, Long credentialVersion) {
        return user.filter(u -> u.getDeletedAt() == null)
                .filter(u -> Long.valueOf(u.getCredentialVersion()).equals(credentialVersion))
                .orElseThrow(() -> new BusinessException(AuthErrorCode.UNAUTHORIZED));
    }
}
