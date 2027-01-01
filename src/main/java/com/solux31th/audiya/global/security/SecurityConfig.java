package com.solux31th.audiya.global.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    private static final int MIN_INTERNAL_KEY_LENGTH = 32;

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${app.internal.api-key}") String internalApiKey,
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.ai-call.ticket-secret}") String ticketSecret,
            @Value("${app.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) throws Exception {
        // 환경변수가 없으면 값이 치환되지 않은 채로 들어오므로, 이 경우도 시작할 때 막는다
        if (internalApiKey.startsWith("${")
                || internalApiKey.length() < MIN_INTERNAL_KEY_LENGTH) {
            throw new IllegalStateException("환경변수 INTERNAL_API_KEY를 32자 이상으로 설정해 주세요.");
        }
        if (internalApiKey.equals(jwtSecret) || internalApiKey.equals(ticketSecret)) {
            throw new IllegalStateException("INTERNAL_API_KEY는 JWT_SECRET, AI_CALL_TICKET_SECRET과 다른 값으로 설정해 주세요.");
        }
        http
                // 브라우저에서 프론트가 호출할 수 있게 허용한다. preflight(OPTIONS)는 인증 전에 처리된다
                .cors(cors -> cors.configurationSource(corsConfigurationSource(allowedOrigins)))
                // REST API 서버이므로 CSRF, 폼 로그인, HTTP Basic은 사용하지 않는다
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                // 세션을 만들지 않는다 (토큰으로 인증)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 인증이 필요한 요청이 인증 없이 오면 401을 공통 응답 형식으로 돌려준다
                .exceptionHandling(e -> e.authenticationEntryPoint(jwtAuthenticationEntryPoint))
                // Bearer 토큰을 읽는 필터
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // AI 서버가 호출하는 내부 API는 X-Internal-Key로 확인한다
                .addFilterBefore(new InternalApiKeyFilter(internalApiKey, jwtAuthenticationEntryPoint),
                        UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        // 로그인한 사용자만 호출할 수 있는 인증 API
                        .requestMatchers("/auth/logout", "/auth/password").authenticated()
                        // 내 정보 API
                        .requestMatchers("/users/**").authenticated()
                        // 나머지 인증 API (가입, 로그인, 재발급, 비밀번호 재설정)와 Swagger는 누구나 호출
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/internal/**").hasRole("INTERNAL")
                        // AI 통화는 로그인한 사용자만 호출
                        .requestMatchers("/ai-calls/**").authenticated()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // 귀가·경로 API는 로그인한 사용자만 호출
                        .requestMatchers("/trips/**", "/places/**", "/search-histories/**", "/user-places/**",
                                "/safety-facilities/**")
                        .authenticated()
                        // 비상연락처 API 로그인한 사용자만 호출
                        .requestMatchers("/contacts", "/contacts/**").authenticated()
                        // 안전 설정 API 로그인한 사용자만 호출
                        .requestMatchers("/settings", "/settings/**").authenticated()
                        // 다른 도메인은 팀과 합의한 뒤 authenticated()로 바꾼다. 지금은 기존처럼 전체 허용
                        .anyRequest().permitAll());
                        

        return http.build();
    }

    // /internal/** 은 AI 서버만 호출하므로 어떤 출처도 허용하지 않는다 (먼저 등록한 패턴이 우선한다)
    static CorsConfigurationSource corsConfigurationSource(List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        // 보호자 화면의 guardian_session 쿠키를 주고받는다
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/internal/**", new CorsConfiguration());
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
