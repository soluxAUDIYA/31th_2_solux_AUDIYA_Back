package com.solux31th.audiya.domain.route.repository;

import com.solux31th.audiya.domain.route.entity.UserPlace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserPlaceRepository extends JpaRepository<UserPlace, Long> {

    List<UserPlace> findByUserIdAndDeletedAtIsNullOrderByCreatedAtAsc(Long userId);
}
