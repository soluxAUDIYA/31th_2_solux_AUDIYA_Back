package com.solux31th.audiya.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

// Authorization: Bearer 토큰을 읽어서 유효하면 SecurityContext에 userId를 넣는다.
// 토큰이 없거나 유효하지 않으면 인증 없이 통과시킨다. 접근 차단은 SecurityConfig의 경로 규칙이 한다.
// 탈퇴한 계정이거나, 토큰의 비밀번호 버전이 지금 값과 다르면(비밀번호 변경, 재설정 이전에 발급) 유효하지 않은 토큰으로 본다.
// 컨트롤러에서는 @AuthenticationPrincipal Long userId로 꺼낸다.
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtProvider jwtProvider;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER)) {
            jwtProvider.parse(header.substring(BEARER.length()))
                    .filter(this::isCurrentVersion)
                    .ifPresent(claims -> {
                        var authentication = new UsernamePasswordAuthenticationToken(claims.userId(), null, List.of());
                        // 쓰기 시점에 다시 확인할 수 있게 토큰의 비밀번호 버전을 함께 담는다
                        authentication.setDetails(claims.credentialVersion());
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        filterChain.doFilter(request, response);
    }

    private boolean isCurrentVersion(JwtProvider.AccessClaims claims) {
        return userRepository.findActiveCredentialVersion(claims.userId())
                .map(current -> current == claims.credentialVersion())
                .orElse(false);
    }
}