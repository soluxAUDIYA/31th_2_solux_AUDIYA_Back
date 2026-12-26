package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class EmergencyDeadlineScheduler {
    private final EmergencyEventRepository events;
    private final RiskEventService service;

    @Scheduled(fixedDelay = 1000, initialDelay = 1000)
    public void processDeadlines() {
        Instant now = Instant.now();
        var due = events.findPendingDeadlines(EmergencyEvent.Status.WATCH, now,
                now.plusSeconds(EmergencyEvent.COUNTDOWN_SECONDS));
        for (var event : due) {
            try {
                service.expire(event.getTripId(), event.getId());
            } catch (RuntimeException ex) {
                log.error("긴급 사건 마감 처리 실패. 사건 ID={}", event.getId(), ex);
            }
        }
    }
}
