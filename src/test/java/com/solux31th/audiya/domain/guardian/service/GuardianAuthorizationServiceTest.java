package com.solux31th.audiya.domain.guardian.service;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.contact.entity.Contact;
import com.solux31th.audiya.domain.contact.repository.ContactRepository;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.guardian.entity.GuardianSession;
import com.solux31th.audiya.domain.guardian.exception.GuardianErrorCode;
import com.solux31th.audiya.domain.guardian.repository.GuardianAccessTokenRepository;
import com.solux31th.audiya.domain.guardian.repository.GuardianSessionRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class GuardianAuthorizationServiceTest {
    private static final Long TRIP_ID = 10L;
    private static final Long USER_ID = 20L;
    private static final Long CONTACT_ID = 30L;
    private static final Long EVENT_ID = 40L;
    private static final String PHONE = "01000000000";

    private final TripRepository trips = mock(TripRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ContactRepository contacts = mock(ContactRepository.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final GuardianAuthorizationService service = new GuardianAuthorizationService(trips, users, contacts, events);

    private GuardianAccessToken token;
    private Trip trip;
    private User user;
    private Contact contact;
    private EmergencyEvent event;

    @BeforeEach
    void setUp() {
        token = GuardianAccessToken.emergency("hash", TRIP_ID, EVENT_ID, CONTACT_ID, PHONE, Instant.now().plusSeconds(3600));
        trip = mock(Trip.class);
        user = mock(User.class);
        contact = new Contact(user, "보호자", PHONE, 1);
        contact.markVerified();
        event = EmergencyEvent.manualSos(TRIP_ID, Instant.now());
        when(trips.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(trip.getUserId()).thenReturn(USER_ID);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(contacts.findByIdAndUserAndDeletedAtIsNull(CONTACT_ID, user)).thenReturn(Optional.of(contact));
        when(events.findById(EVENT_ID)).thenReturn(Optional.of(event));
    }

    @Test
    void permitsEligibleGuardianAndRepeatsValidationOnEachRequest() {
        assertThat(service.isAuthorized(token)).isTrue();
        assertThat(service.isAuthorized(token)).isTrue();
        verify(contacts, times(2)).findByIdAndUserAndDeletedAtIsNull(CONTACT_ID, user);
        verify(events, times(2)).findById(EVENT_ID);

        contact.changeSmsEnabled(false);
        assertThat(service.isAuthorized(token)).isFalse();
    }

    @Test
    void rejectsMissingOrDeletedTripAndDeletedOwner() {
        when(trips.findById(TRIP_ID)).thenReturn(Optional.empty());
        assertThat(service.isAuthorized(token)).isFalse();
        when(trips.findById(TRIP_ID)).thenReturn(Optional.of(trip));
        when(trip.isDeleted()).thenReturn(true);
        assertThat(service.isAuthorized(token)).isFalse();
        when(trip.isDeleted()).thenReturn(false);
        when(users.findById(USER_ID)).thenReturn(Optional.empty());
        assertThat(service.isAuthorized(token)).isFalse();
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        when(user.getDeletedAt()).thenReturn(LocalDateTime.now());
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(contacts, events);
    }

    @Test
    void rejectsWrongOwnerOrDeletedContact() {
        // 소유자가 다르거나 삭제된 연락처는 repository의 소유자·미삭제 조건에서 제외한다.
        when(contacts.findByIdAndUserAndDeletedAtIsNull(CONTACT_ID, user)).thenReturn(Optional.empty());
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(events);
    }

    @Test
    void rejectsChangedPhoneEvenAfterReverification() {
        contact.updateContact("보호자", "01000000001");
        assertThat(service.isAuthorized(token)).isFalse();
        contact.markVerified();
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(events);
    }

    @Test
    void rejectsUnverifiedOrSmsDisabledContact() {
        contact.updateContact("보호자", "01000000001");
        contact.updateContact("보호자", PHONE);
        assertThat(service.isAuthorized(token)).isFalse();
        contact.markVerified();
        contact.changeSmsEnabled(false);
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(events);
    }

    @Test
    void rejectsMissingUnescalatedOrUnrelatedSosEvent() {
        when(events.findById(EVENT_ID)).thenReturn(Optional.empty());
        assertThat(service.isAuthorized(token)).isFalse();
        when(events.findById(EVENT_ID)).thenReturn(Optional.of(
                EmergencyEvent.manualSos(999L, Instant.now())));
        assertThat(service.isAuthorized(token)).isFalse();
        when(events.findById(EVENT_ID)).thenReturn(Optional.of(
                EmergencyEvent.watch(TRIP_ID, "STOPPED", Instant.now(), Instant.now(), 15)));
        assertThat(service.isAuthorized(token)).isFalse();
    }

    @Test
    void permitsReportOnlyWithMatchingPurposeAndNoEmergencyEvent() {
        ReflectionTestUtils.setField(token, "purpose", "TRIP_REPORT");
        assertThat(service.isAuthorized(token)).isFalse();
        ReflectionTestUtils.setField(token, "emergencyEventId", null);
        assertThat(service.isAuthorized(token)).isTrue();
        ReflectionTestUtils.setField(token, "purpose", "EMERGENCY");
        assertThat(service.isAuthorized(token)).isFalse();
        ReflectionTestUtils.setField(token, "purpose", "UNKNOWN");
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(events);
    }

    @Test
    void previouslyEscalatedResolvedEventRetainsLinkScopeUntilExpiryOrRevocation() {
        event.endWithTrip(Instant.now());
        assertThat(service.isAuthorized(token)).isTrue();
        ReflectionTestUtils.setField(token, "revokedAt", Instant.now());
        assertThat(service.isAuthorized(token)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void checksCurrentEligibilityAtLinkIssueSessionCreationAndQuery() {
        var tokens = mock(GuardianAccessTokenRepository.class);
        var sessions = mock(GuardianSessionRepository.class);
        ObjectProvider<GuardianAuthorization> checker = mock(ObjectProvider.class);
        when(checker.getIfAvailable()).thenReturn(service);
        when(checker.getObject()).thenReturn(service);
        ObjectProvider<LocalSmsSender> localSender = mock(ObjectProvider.class);

        var linkService = new GuardianLinkService(tokens, checker, localSender);
        ReflectionTestUtils.setField(linkService, "url", "https://example.invalid/sos");
        ReflectionTestUtils.setField(linkService, "ttlSeconds", 86400L);
        when(tokens.save(any(GuardianAccessToken.class))).thenAnswer(invocation -> {
            GuardianAccessToken issued = invocation.getArgument(0);
            ReflectionTestUtils.setField(issued, "id", 1L);
            return issued;
        });
        assertThat(linkService.issue(TRIP_ID, EVENT_ID, CONTACT_ID, PHONE).tokenId()).isEqualTo(1L);

        ReflectionTestUtils.setField(token, "id", 1L);
        when(tokens.findByTokenHash(anyString())).thenReturn(Optional.of(token));
        when(tokens.findById(1L)).thenReturn(Optional.of(token));
        var sessionService = new GuardianService(tokens, sessions, checker);
        var issuedSession = sessionService.createSession("valid-link");
        when(sessions.findById(GuardianService.hash(issuedSession.secret()))).thenReturn(Optional.of(
                new GuardianSession(GuardianService.hash(issuedSession.secret()), 1L, issuedSession.response().expiresAt())));
        ObjectProvider<GuardianQuerySource> queryProvider = mock(ObjectProvider.class);
        ObjectProvider<GuardianReportSource> reportProvider = mock(ObjectProvider.class);
        var query = new GuardianQueryService(sessions, tokens, checker, queryProvider, reportProvider);
        var source = mock(GuardianQuerySource.class);
        when(queryProvider.getIfAvailable()).thenReturn(source);
        query.currentAlert(issuedSession.secret());
        verify(source).getCurrentAlert(token);

        contact.changeSmsEnabled(false);
        assertThatThrownBy(() -> linkService.issue(TRIP_ID, EVENT_ID, CONTACT_ID, PHONE))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> sessionService.createSession("valid-link"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(GuardianErrorCode.INVALID_LINK));
        assertThatThrownBy(() -> query.currentAlert(issuedSession.secret()))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(GuardianErrorCode.FORBIDDEN_SCOPE));
        verify(source, times(1)).getCurrentAlert(token);
        verify(tokens, times(1)).save(any(GuardianAccessToken.class));
        verify(sessions, times(1)).save(any(GuardianSession.class));
    }

    @Test
    void rejectsExpiredRevokedOrIncompleteTokenBeforeDataLookup() {
        assertThat(service.isAuthorized(null)).isFalse();
        ReflectionTestUtils.setField(token, "expiresAt", Instant.now().minusSeconds(1));
        assertThat(service.isAuthorized(token)).isFalse();
        ReflectionTestUtils.setField(token, "expiresAt", Instant.now().plusSeconds(60));
        ReflectionTestUtils.setField(token, "revokedAt", Instant.now());
        assertThat(service.isAuthorized(token)).isFalse();
        ReflectionTestUtils.setField(token, "revokedAt", null);
        ReflectionTestUtils.setField(token, "recipientPhoneNumber", "");
        assertThat(service.isAuthorized(token)).isFalse();
        verifyNoInteractions(trips, users, contacts, events);
    }
}
