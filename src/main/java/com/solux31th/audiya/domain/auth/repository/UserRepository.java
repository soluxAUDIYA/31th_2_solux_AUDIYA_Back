package com.solux31th.audiya.domain.auth.repository;

import com.solux31th.audiya.domain.auth.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByPhoneNumber(String phoneNumber);

    // 탈퇴하지 않은 계정을 전화번호로 조회
    Optional<User> findByPhoneNumberAndDeletedAtIsNull(String phoneNumber);

    // 연락처 변경용: 탈퇴하지 않은 유저 행 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
       select u from User u
       where u.id = :userId
        and u.deletedAt is null
       """)
    Optional<User> findActiveByIdForUpdate(
      @Param("userId") Long userId
    );
}
    // 비밀번호 변경, 재설정용. 행을 잠가서 같은 계정의 변경 요청이 동시에 와도 하나씩 처리한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    // access 토큰 검증용. 탈퇴하지 않은 계정의 현재 비밀번호 버전만 조회한다
    @Query("select u.credentialVersion from User u where u.id = :id and u.deletedAt is null")
    Optional<Long> findActiveCredentialVersion(@Param("id") Long id);
}
