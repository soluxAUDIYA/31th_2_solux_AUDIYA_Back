package com.solux31th.audiya.global.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

// /internal/** 요청은 X-Internal-Key가 맞아야 통과한다 (AI 서버만 호출). 키가 없거나 틀리면 사용자 토큰이 있어도 401
// 빈으로 등록하면 서블릿 필터로 한 번 더 걸리므로 SecurityConfig에서 직접 만든다
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Key";

    private final byte[] apiKey;
    private final AuthenticationEntryPoint entryPoint;

    public InternalApiKeyFilter(String apiKey, AuthenticationEntryPoint entryPoint) {
        this.apiKey = apiKey.getBytes(StandardCharsets.UTF_8);
        this.entryPoint = entryPoint;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        // 비교 시간으로 키를 추측할 수 없게 isEqual을 쓴다
        if (header == null || !MessageDigest.isEqual(apiKey, header.getBytes(StandardCharsets.UTF_8))) {
            SecurityContextHolder.clearContext();
            entryPoint.commence(request, response, new BadCredentialsException("internal api key"));
            return;
        }
        var authentication = new UsernamePasswordAuthenticationToken(
                "ai-server", null, List.of(new SimpleGrantedAuthority("ROLE_INTERNAL")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }
}
