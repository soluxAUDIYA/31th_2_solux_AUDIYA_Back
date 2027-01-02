package com.solux31th.audiya.domain.guardian.service;

import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.contact.repository.ContactRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class GuardianAuthorizationService implements GuardianAuthorization {

    private final TripRepository trips;
    private final UserRepository users;
    private final ContactRepository contacts;
    private final EmergencyEventRepository events;

    @Override
    @Transactional(readOnly = true)
    public boolean isAuthorized(GuardianAccessToken token) {
        if (token == null || token.getTripId() == null || token.getContactId() == null
                || token.getRecipientPhoneNumber() == null || token.getRecipientPhoneNumber().isBlank()
                || token.getRevokedAt() != null || token.getExpiresAt() == null
                || !Instant.now().isBefore(token.getExpiresAt())) {
            return false;
        }

        boolean emergency = "EMERGENCY".equals(token.getPurpose());
        boolean report = "TRIP_REPORT".equals(token.getPurpose());
        if ((!emergency && !report)
                || (emergency && token.getEmergencyEventId() == null)
                || (report && token.getEmergencyEventId() != null)) {
            return false;
        }

        var trip = trips.findById(token.getTripId()).orElse(null);
        if (trip == null || trip.isDeleted() || trip.getUserId() == null) {
            return false;
        }
        var user = users.findById(trip.getUserId()).filter(owner -> owner.getDeletedAt() == null).orElse(null);
        if (user == null) {
            return false;
        }

        boolean eligible = contacts.findByIdAndUserAndDeletedAtIsNull(token.getContactId(), user)
                .filter(contact -> Boolean.TRUE.equals(contact.getIsVerified()))
                .filter(contact -> Boolean.TRUE.equals(contact.getSmsEnabled()))
                .filter(contact -> token.getRecipientPhoneNumber().equals(contact.getPhoneNumber()))
                .isPresent();
        if (!eligible) {
            return false;
        }

        // 사건이 실제 SOS로 격상되었는지 확인한다. 해제 후 링크 폐기는 별도 정책이다.
        return !emergency || events.findById(token.getEmergencyEventId())
                .filter(event -> token.getTripId().equals(event.getTripId()))
                .filter(event -> event.getEscalatedAt() != null)
                .isPresent();
    }
}
