package com.solux31th.audiya.domain.aicall.service;

import com.solux31th.audiya.domain.aicall.dto.request.AiDetectionRequest;
import com.solux31th.audiya.domain.aicall.dto.response.AiDetectionResponse;
import com.solux31th.audiya.domain.aicall.entity.AiDetectionEvent;
import com.solux31th.audiya.domain.aicall.entity.AiDetectionType;
import com.solux31th.audiya.domain.aicall.exception.AiCallErrorCode;
import com.solux31th.audiya.domain.aicall.repository.AiCallSessionRepository;
import com.solux31th.audiya.domain.aicall.repository.AiDetectionEventRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;

// AI 서버가 보낸 위험 감지를 저장한다. 긴급 상황(SOS 확인)으로 잇는 것은 후속 작업이다
@Service
@RequiredArgsConstructor
public class AiDetectionService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final AiDetectionEventRepository aiDetectionEventRepository;
    private final AiCallSessionRepository aiCallSessionRepository;
    private final TripRepository tripRepository;

    @Transactional
    public AiDetectionResponse receive(AiDetectionRequest request) {
        // 귀가 행을 잠가서 같은 감지가 동시에 와도 한 번만 저장한다
        Trip trip = tripRepository.findByIdForUpdate(request.tripId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(AiCallErrorCode.TRIP_NOT_FOUND));
        AiDetectionType type = AiDetectionType.valueOf(request.eventType());

        // 재전송은 귀가가 끝난 뒤에 와도 처음 저장한 결과를 돌려준다
        var saved = aiDetectionEventRepository.findByEventId(request.eventId());
        if (saved.isPresent()) {
            AiDetectionEvent event = saved.get();
            if (!event.getTripId().equals(request.tripId()) || event.getEventType() != type) {
                throw new BusinessException(AiCallErrorCode.AI_DETECTION_CONFLICT);
            }
            return new AiDetectionResponse(event.getId());
        }

        if (trip.getStatus() != TripStatus.IN_PROGRESS) {
            throw new BusinessException(AiCallErrorCode.TRIP_NOT_IN_PROGRESS);
        }
        // 통화가 끝난 직후의 감지도 받으므로 통화 상태는 보지 않는다
        if (request.aiCallSessionId() != null && aiCallSessionRepository.findById(request.aiCallSessionId())
                .filter(session -> session.getTripId().equals(request.tripId()))
                .isEmpty()) {
            throw new BusinessException(AiCallErrorCode.AI_CALL_NOT_FOUND);
        }

        AiDetectionEvent event = aiDetectionEventRepository.save(AiDetectionEvent.builder()
                .eventId(request.eventId())
                .tripId(request.tripId())
                .aiCallSessionId(request.aiCallSessionId())
                .eventType(type)
                .score(request.score() == null ? null : request.score().setScale(4, RoundingMode.HALF_UP))
                .modelVersion(request.modelVersion())
                .detectedAt(LocalDateTime.ofInstant(request.detectedAt(), SEOUL))
                .build());
        return new AiDetectionResponse(event.getId());
    }
}
