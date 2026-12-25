package com.solux31th.audiya.domain.auth.repository;

import com.solux31th.audiya.domain.auth.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByPhoneNumber(String phoneNumber);

    // 탈퇴하지 않은 계정을 전화번호로 조회
    Optional<User> findByPhoneNumberAndDeletedAtIsNull(String phoneNumber);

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