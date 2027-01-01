package com.solux31th.audiya.global.security;

import com.solux31th.audiya.domain.auth.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private static final String SECRET = "test-secret-key-test-secret-key-0123456789";

    private final JwtProvider jwtProvider = new JwtProvider(SECRET, 1800);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtProvider, userRepository);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void 비밀번호_버전이_같으면_인증한다() throws Exception {
        when(userRepository.findActiveCredentialVersion(1L)).thenReturn(Optional.of(2L));

        assertThat(authenticate(jwtProvider.createAccessToken(1L, 2L))).isNotNull()
                .extracting(Authentication::getPrincipal).isEqualTo(1L);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getDetails()).isEqualTo(2L);
    }

    @Test
    void 비밀번호를_바꾸기_전에_발급한_토큰은_인증하지_않는다() throws Exception {
        when(userRepository.findActiveCredentialVersion(1L)).thenReturn(Optional.of(3L));

        assertThat(authenticate(jwtProvider.createAccessToken(1L, 2L))).isNull();
    }

    @Test
    void 탈퇴한_계정의_토큰은_인증하지_않는다() throws Exception {
        when(userRepository.findActiveCredentialVersion(1L)).thenReturn(Optional.empty());

        assertThat(authenticate(jwtProvider.createAccessToken(1L, 0L))).isNull();
    }

    @Test
    void 버전_클레임이_없는_이전_토큰은_버전_0으로_본다() throws Exception {
        String legacy = Jwts.builder().subject("1").issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();

        when(userRepository.findActiveCredentialVersion(1L)).thenReturn(Optional.of(0L));
        assertThat(authenticate(legacy)).isNotNull();

        SecurityContextHolder.clearContext();
        when(userRepository.findActiveCredentialVersion(1L)).thenReturn(Optional.of(1L));
        assertThat(authenticate(legacy)).isNull();
    }

    private Authentication authenticate(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
