package com.solux31th.audiya.domain.aicall.repository;

import com.solux31th.audiya.domain.aicall.entity.AiDetectionEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiDetectionEventRepository extends JpaRepository<AiDetectionEvent, Long> {

    Optional<AiDetectionEvent> findByEventId(String eventId);
}
