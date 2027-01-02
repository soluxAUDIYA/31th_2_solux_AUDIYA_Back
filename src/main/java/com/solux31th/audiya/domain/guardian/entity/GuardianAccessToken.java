package com.solux31th.audiya.domain.guardian.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.Instant;

@Entity
@Table(name = "guardian_access_token")
@Getter
@NoArgsConstructor
public class GuardianAccessToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "guardian_access_token_id")
    private Long id;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false, length = 20) private String purpose;
    @Column(name = "recipient_phone_number", nullable = false) private String recipientPhoneNumber;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "revoked_at") private Instant revokedAt;
    @Column(name = "last_accessed_at") private Instant lastAccessedAt;
    @Column(name = "trip_id", nullable = false) private Long tripId;
    @Column(name = "emergency_contact_id", nullable = false) private Long contactId;
    @Column(name = "emergency_event_id") private Long emergencyEventId;
    public void accessedAt(Instant now) { lastAccessedAt = now; }

    public static GuardianAccessToken emergency(String hash, Long tripId, Long eventId, Long contactId,
                                                String phoneNumber, Instant expiresAt) {
        return create(hash, "EMERGENCY", tripId, eventId, contactId, phoneNumber, expiresAt);
    }

    public static GuardianAccessToken report(String hash, Long tripId, Long contactId,
                                            String phoneNumber, Instant expiresAt) {
        return create(hash, "TRIP_REPORT", tripId, null, contactId, phoneNumber, expiresAt);
    }

    private static GuardianAccessToken create(String hash, String purpose, Long tripId, Long eventId,
                                              Long contactId, String phoneNumber, Instant expiresAt) {
        GuardianAccessToken token = new GuardianAccessToken();
        token.tokenHash = hash;
        token.purpose = purpose;
        token.tripId = tripId;
        token.emergencyEventId = eventId;
        token.contactId = contactId;
        token.recipientPhoneNumber = phoneNumber;
        token.expiresAt = expiresAt;
        return token;
    }
}
