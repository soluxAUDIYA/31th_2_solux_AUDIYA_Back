package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.RiskEventReceipt;
import com.solux31th.audiya.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RiskEventTest {
    private final Instant now = Instant.parse("2026-11-08T12:35:00Z");

    @Test
    void countdownStartsOnlyAfterNoResponseAndCannotBeExtended() {
        var event = EmergencyEvent.watch(12L, "OFF_ROUTE", now);
        assertThat(event.getCheckInDeadlineAt()).isNull();
        assertThat(event.startCountdown(now.plusSeconds(4))).isTrue();
        assertThat(event.startCountdown(now.plusSeconds(9))).isFalse();
        assertThat(event.due(now.plusSeconds(13))).isFalse();
        assertThat(event.due(now.plusSeconds(14))).isTrue();
        event.escalate(now.plusSeconds(14));
        assertThat(event.startCountdown(now.plusSeconds(15))).isFalse();
        assertThat(event.due(now.plusSeconds(16))).isFalse();
    }

    @Test
    void endedTripCannotEscalate() {
        var event = EmergencyEvent.watch(12L, "STOPPED", now);
        event.startCountdown(now);
        event.endWithTrip(now.plusSeconds(5));
        assertThat(event.getStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
        assertThat(event.due(now.plusSeconds(10))).isFalse();
        assertThat(event.startCountdown(now.plusSeconds(20))).isFalse();
    }

    @Test
    void ignoredEventStillDetectsDuplicateAndConflictingRequests() {
        var receipt = new RiskEventReceipt("risk-1", 12L, "original", now, null);
        assertThat(receipt.replay(12L, "original").duplicate()).isTrue();
        assertThat(receipt.replay(12L, "original").accepted()).isFalse();
        assertThatThrownBy(() -> receipt.replay(13L, "original")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> receipt.replay(12L, "changed")).isInstanceOf(BusinessException.class);
    }
}
