package com.solux31th.audiya.domain.emergency.service;

import com.solux31th.audiya.domain.emergency.dto.RiskEventRequest;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.RiskEventReceipt;
import com.solux31th.audiya.domain.emergency.exception.EmergencyErrorCode;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.repository.RiskEventReceiptRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.LockTimeoutException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RiskEventServiceTest {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private final EntityManager em = mock();
    private final EmergencyService emergency = mock();
    private final EmergencyEventRepository events = mock();
    private final EmergencyEventLogRepository logs = mock();
    private final RiskEventReceiptRepository receipts = mock();
    private final SosNotificationService notifications = mock();
    private final PlatformTransactionManager transactions = mock();
    private final AutoSosReadiness readiness = mock();
    private final JsonMapper mapper = new JsonMapper();
    private final RiskEventService service = new RiskEventService(em, emergency, events, logs,
            receipts, notifications, mapper, VALIDATORS.getValidator(), transactions, readiness);
    private final Instant now = Instant.parse("2026-11-08T12:35:00Z");
    private final RiskEventRequest request = new RiskEventRequest("risk-1", "OFF_ROUTE", "경로 이탈", now);

    @BeforeEach
    void setup() {
        service.setInitialWaitSeconds(15);
        when(readiness.status()).thenReturn(AutoSosReadiness.Status.READY);
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @AfterAll
    static void closeValidator() {
        VALIDATORS.close();
    }

    @Test
    void internalCallCreatesWatchAndCommitsBeforeReturning() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(Trip.builder().userId(7L).build());
        when(events.save(any())).thenAnswer(invocation -> {
            EmergencyEvent event = invocation.getArgument(0);
            ReflectionTestUtils.setField(event, "id", 41L);
            assertThat(event.getCheckInDeadlineAt()).isEqualTo(event.countdownStartsAt().plusSeconds(10));
            return event;
        });
        when(receipts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.receive(12L, request);

        assertThat(result.accepted()).isTrue();
        assertThat(result.duplicate()).isFalse();
        assertThat(result.emergencyEventId()).isEqualTo(41L);
        assertThat(result.state()).isEqualTo("WATCH");
        verify(logs, times(2)).save(any());
        verify(transactions).commit(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void blocksNewWatchWhenDisabledOrIntegrationIsUnavailableAndDoesNotAcknowledge() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(Trip.builder().userId(7L).build());
        for (var status : List.of(AutoSosReadiness.Status.DISABLED, AutoSosReadiness.Status.CONTACT_UNAVAILABLE,
                AutoSosReadiness.Status.LINK_UNAVAILABLE, AutoSosReadiness.Status.SMS_SENDER_UNAVAILABLE,
                AutoSosReadiness.Status.CHECK_FAILED)) {
            when(readiness.status()).thenReturn(status);
            assertThatThrownBy(() -> service.receive(12L, request))
                    .isInstanceOfSatisfying(BusinessException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(EmergencyErrorCode.AUTO_SOS_UNAVAILABLE));
        }
        verifyNoInteractions(events, logs, notifications);
        verify(receipts, never()).save(any());
        verify(transactions, times(5)).rollback(any());
    }

    @Test
    void existingWatchAndEscalatedIncidentStillReceiveRiskWhileDisabled() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(Trip.builder().userId(7L).build());
        when(readiness.status()).thenReturn(AutoSosReadiness.Status.DISABLED);
        var event = EmergencyEvent.watch(12L, "STOPPED", now, now, 15);
        ReflectionTestUtils.setField(event, "id", 41L);
        when(emergency.activeEvent(12L)).thenReturn(Optional.of(event));
        when(receipts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.receive(12L, request).state()).isEqualTo("WATCH");
        event.escalate(now);
        var second = new RiskEventRequest("risk-2", "STOPPED", "정지", now);
        assertThat(service.receive(12L, second).state()).isEqualTo("ESCALATED");
        verify(events, never()).save(any());
        verify(logs, times(2)).save(any());
        verifyNoInteractions(notifications, readiness);
    }

    @Test
    void previouslyAcceptedEventReplaysWhileDisabled() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(Trip.builder().userId(7L).build());
        when(readiness.status()).thenReturn(AutoSosReadiness.Status.DISABLED);
        var event = EmergencyEvent.watch(12L, "OFF_ROUTE", now, now, 15);
        ReflectionTestUtils.setField(event, "id", 41L);
        when(receipts.findByEventId("risk-1")).thenReturn(Optional.of(
                new RiskEventReceipt("risk-1", 12L, mapper.writeValueAsString(request), now, event)));
        var result = service.receive(12L, request);
        assertThat(result.accepted()).isTrue();
        assertThat(result.duplicate()).isTrue();
        assertThat(result.emergencyEventId()).isEqualTo(41L);
        verifyNoInteractions(readiness, events, logs);
    }

    @Test
    void rejectsInvalidInputsBeforeAccessingDatabase() {
        for (var invalid : List.of(new RiskEventRequest("", "OFF_ROUTE", "경로 이탈", now),
                new RiskEventRequest("a".repeat(96), "OFF_ROUTE", "경로 이탈", now),
                new RiskEventRequest("risk-1", "MANUAL_SOS", "경로 이탈", now),
                new RiskEventRequest("risk-1", "STOPPED", " ", now),
                new RiskEventRequest("risk-1", "STOPPED", "정지", null))) {
            assertThatThrownBy(() -> service.receive(12L, invalid))
                    .isInstanceOfSatisfying(BusinessException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_FAILED));
        }
        assertThatThrownBy(() -> service.receive(null, request)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.receive(12L, null)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(em, receipts, transactions);
    }

    @Test
    void rejectsCallInsideLocationTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> service.receive(12L, request)).isInstanceOf(IllegalTransactionStateException.class);
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        verifyNoInteractions(em, transactions);
    }

    @Test
    void ignoresInactiveTripAndStoresReceipt() {
        inactiveTrip();
        when(receipts.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var result = service.receive(12L, request);
        assertThat(result.accepted()).isFalse();
        assertThat(result.state()).isEqualTo("NORMAL");
        verify(receipts).save(any());
        verifyNoInteractions(events, logs, notifications);
    }

    @Test
    void duplicateReturnsSavedResultWithoutCreatingEvent() {
        inactiveTrip();
        when(receipts.findByEventId("risk-1")).thenReturn(Optional.of(receipt(12L)));
        var result = service.receive(12L, request);
        assertThat(result.duplicate()).isTrue();
        verify(receipts, never()).save(any());
        verifyNoInteractions(events, logs);
    }

    @Test
    void uniqueKeyRaceRollsBackBeforeReplaying() {
        inactiveTrip();
        when(receipts.findByEventId("risk-1")).thenReturn(Optional.empty(), Optional.of(receipt(12L)));
        when(receipts.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThat(service.receive(12L, request).duplicate()).isTrue();
        var order = inOrder(transactions, receipts);
        order.verify(transactions).getTransaction(any());
        order.verify(receipts).findByEventId("risk-1");
        order.verify(receipts).save(any());
        order.verify(transactions).rollback(any());
        order.verify(transactions).getTransaction(any());
        order.verify(receipts).findByEventId("risk-1");
        order.verify(transactions).commit(any());
    }

    @Test
    void uniqueKeyRaceWithDifferentTripIsConflict() {
        inactiveTrip();
        when(receipts.findByEventId("risk-1")).thenReturn(Optional.empty(), Optional.of(receipt(13L)));
        when(receipts.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> service.receive(12L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(EmergencyErrorCode.RISK_EVENT_CONFLICT));
        verify(transactions, times(2)).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void storageFailureRollsBackAndIsNotAcknowledged() {
        inactiveTrip();
        when(receipts.save(any())).thenThrow(new DataAccessResourceFailureException("unavailable"));
        assertThatThrownBy(() -> service.receive(12L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(EmergencyErrorCode.RISK_EVENT_UNAVAILABLE));
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void lockTimeoutRollsBackAndReturnsUnavailable() {
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenThrow(new LockTimeoutException());
        assertThatThrownBy(() -> service.receive(12L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(EmergencyErrorCode.RISK_EVENT_UNAVAILABLE));
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
        verifyNoInteractions(receipts, events, logs, notifications);
    }

    @Test
    void missingTripIsRejectedWithoutCreatingEvent() {
        assertThatThrownBy(() -> service.receive(12L, request))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(EmergencyErrorCode.TRIP_NOT_FOUND));
        verifyNoInteractions(receipts, events, logs);
    }

    private RiskEventReceipt receipt(Long tripId) {
        return new RiskEventReceipt("risk-1", tripId, mapper.writeValueAsString(request), now, null);
    }

    private void inactiveTrip() {
        Trip trip = Trip.builder().userId(7L).build();
        ReflectionTestUtils.setField(trip, "status", TripStatus.COMPLETED);
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(trip);
    }
}
