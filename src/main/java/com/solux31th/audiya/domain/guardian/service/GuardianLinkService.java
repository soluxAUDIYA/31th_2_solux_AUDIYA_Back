package com.solux31th.audiya.domain.guardian.service;

import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.guardian.repository.GuardianAccessTokenRepository;
import com.solux31th.audiya.global.sms.LocalSmsSender;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class GuardianLinkService {

    private final GuardianAccessTokenRepository tokens;
    private final ObjectProvider<GuardianAuthorization> authorization;
    private final ObjectProvider<LocalSmsSender> localSender;
    private final SecureRandom random = new SecureRandom();

    @Value("${app.guardian.emergency-url:}")
    private String url;

    @Value("${app.guardian.link-ttl-seconds:0}")
    private long ttlSeconds;

    public boolean available() {
        // 로컬 발송기는 본문 전체를 로그에 남기므로 실제 접근 링크를 넘기지 않는다.
        return url.startsWith("https://") && ttlSeconds > 0
                && authorization.getIfAvailable() != null && localSender.getIfAvailable() == null;
    }

    public Link issue(Long tripId, Long eventId, Long contactId, String phoneNumber) {
        if (!available()) {
            throw new IllegalStateException("보호자 링크를 발급할 수 없습니다.");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        GuardianAccessToken token = GuardianAccessToken.emergency(GuardianService.hash(secret), tripId,
                eventId, contactId, phoneNumber, Instant.now().plusSeconds(ttlSeconds));
        if (!authorization.getObject().isAuthorized(token)) {
            throw new IllegalStateException("보호자 접근 권한을 확인할 수 없습니다.");
        }
        return new Link(tokens.save(token).getId(), url + "#token=" + secret);
    }

    public record Link(Long tokenId, String url) {}
}
