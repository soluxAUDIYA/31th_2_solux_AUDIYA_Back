package com.solux31th.audiya.domain.route.repository;

import com.solux31th.audiya.domain.route.entity.PlaceType;
import com.solux31th.audiya.domain.route.entity.UserPlace;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserPlaceRepository extends JpaRepository<UserPlace, Long> {

    List<UserPlace> findByUserIdAndDeletedAtIsNullOrderByCreatedAtAsc(Long userId);

    boolean existsByUserIdAndPlaceTypeAndDeletedAtIsNull(Long userId, PlaceType placeType);

    boolean existsByUserIdAndPlaceTypeAndDeletedAtIsNullAndIdNot(Long userId, PlaceType placeType, Long id);

    // 수정·삭제용 조회. 행 잠금을 걸어 같은 장소에 대한 수정과 삭제가 서로의 변경을 덮어쓰지 않게 한다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from UserPlace p where p.id = :userPlaceId")
    Optional<UserPlace> findByIdForUpdate(@Param("userPlaceId") Long userPlaceId);
}
