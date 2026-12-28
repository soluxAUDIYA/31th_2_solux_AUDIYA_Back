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
    void countdownUsesServerReceiptTimeAndConfiguredWait() {
        var event = EmergencyEvent.watch(12L, "OFF_ROUTE", now.minusSeconds(60), now, 15);
        assertThat(event.countdownStartsAt()).isEqualTo(now.plusSeconds(15));
        assertThat(event.due(now.plusSeconds(25).minusNanos(1))).isFalse();
        assertThat(event.due(now.plusSeconds(25))).isTrue();
        event.escalate(now.plusSeconds(25));
        assertThat(event.due(now.plusSeconds(26))).isFalse();

        var shorter = EmergencyEvent.watch(12L, "STOPPED", now, now, 3);
        assertThat(shorter.countdownStartsAt()).isEqualTo(now.plusSeconds(3));
        assertThat(shorter.getCheckInDeadlineAt()).isEqualTo(now.plusSeconds(13));
    }

    @Test
    void endedTripCannotEscalate() {
        var event = EmergencyEvent.watch(12L, "STOPPED", now, now, 15);
        event.endWithTrip(now.plusSeconds(5));
        assertThat(event.getStatus()).isEqualTo(EmergencyEvent.Status.RESOLVED);
        assertThat(event.due(now.plusSeconds(25))).isFalse();
        assertThatThrownBy(() -> event.escalate(now.plusSeconds(25)))
                .isInstanceOf(IllegalStateException.class);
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
