package com.solux31th.audiya.domain.auth.entity;

import com.solux31th.audiya.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(name = "user")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 50)
    private String nickname;

    // BCrypt 해시
    @Column(nullable = false, length = 255)
    private String password;

    @Column(name = "phone_number", nullable = false, unique = true, length = 20)
    private String phoneNumber;

    @Column(name = "onboarding_completed", nullable = false)
    private boolean onboardingCompleted;

    @Column(name = "password_changed_at")
    private LocalDateTime passwordChangedAt;

    // 비밀번호가 바뀔 때마다 1씩 올린다. 토큰에 발급 당시 값을 담아 두고, 지금 값과 다르면 이전 비밀번호로 받은 토큰으로 보고 거절한다
    @Column(name = "credential_version", nullable = false)
    private long credentialVersion;

    // 탈퇴 시각 (soft delete)
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Builder
    private User(String name, String nickname, String password, String phoneNumber) {
        this.name = name;
        this.nickname = nickname;
        this.password = password;
        this.phoneNumber = phoneNumber;
        this.onboardingCompleted = false;
    }

    // 닉네임 변경 (형식 검증은 요청 DTO에서 한다)
    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    // 비밀번호 변경 (BCrypt로 인코딩된 값을 받는다). 변경 시각을 기록하고, 이전에 발급한 토큰이 모두 무효가 되도록 버전을 올린다
    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
        this.passwordChangedAt = LocalDateTime.now();
        this.credentialVersion++;
    }

    // 안전 문구 최초 등록이 완료되면 호출한다.
    public void completeOnboarding() {
        this.onboardingCompleted = true;
    }
}
