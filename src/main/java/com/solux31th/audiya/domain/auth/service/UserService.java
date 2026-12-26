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
    public UserMeResponse getMe(Long userId) {
        User user = requireActive(userRepository.findById(userId));
        return new UserMeResponse(user.getName(), user.getNickname());
    }

    @Transactional
    public NicknameResponse changeNickname(Long userId, NicknameUpdateRequest request) {
        // 행을 잠근다. 수정하면 모든 컬럼을 다시 저장하므로, 동시에 바뀐 비밀번호를 이전 값으로 덮어쓰지 않게 한다
        User user = requireActive(userRepository.findByIdForUpdate(userId));
        user.changeNickname(request.nickname());
        return new NicknameResponse(user.getNickname());
    }

    // access 토큰이 아직 유효해도 탈퇴한 계정이면 거절한다
    private User requireActive(Optional<User> user) {
        return user.filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> new BusinessException(AuthErrorCode.UNAUTHORIZED));
    }
}
