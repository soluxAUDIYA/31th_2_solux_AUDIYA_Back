package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.emergency.controller.EmergencyStreamController;
import com.solux31th.audiya.domain.emergency.dto.EmergencyStateResponse;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.emergency.service.EmergencySnapshot;
import com.solux31th.audiya.global.security.JwtAuthenticationEntryPoint;
import com.solux31th.audiya.global.security.JwtAuthenticationFilter;
import com.solux31th.audiya.global.security.JwtProvider;
import com.solux31th.audiya.global.security.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(EmergencyStreamSecurityTest.Config.class)
@TestPropertySource(properties = {
        "app.internal.api-key=test-only-internal-key-0123456789abcdef",
        "app.jwt.secret=test-only-jwt-secret-0123456789abcdef",
        "app.ai-call.ticket-secret=test-only-ai-ticket-secret-0123456789abcdef"
})
class EmergencyStreamSecurityTest {

    private static final String URL = "/trips/12/emergency/stream";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private EmergencyService service;
    @Autowired
    private UserRepository users;
    @Autowired
    private JwtProvider jwt;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(service, users, jwt);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void authenticatedCompletedTripFinishesAsyncDispatch() throws Exception {
        when(jwt.parse("valid")).thenReturn(Optional.of(new JwtProvider.AccessClaims(7L, 0L)));
        when(users.findActiveCredentialVersion(7L)).thenReturn(Optional.of(0L));
        when(service.streamUpdate(7L, 12L, null)).thenReturn(Optional.of(
                new EmergencySnapshot("12:end", EmergencyStateResponse.normal(12L), true)));

        var result = mvc.perform(get(URL).header("Authorization", "Bearer valid"))
                .andExpect(request().asyncStarted()).andReturn();
        result.getAsyncResult(5000);
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("event:TRIP_ENDED")));
    }

    @Test
    void expiredTokenClosesStreamWithoutAuthenticatingNewRequest() throws Exception {
        when(jwt.parse("expiring")).thenReturn(Optional.of(new JwtProvider.AccessClaims(7L, 0L)),
                Optional.empty());
        when(users.findActiveCredentialVersion(7L)).thenReturn(Optional.of(0L));
        when(service.streamUpdate(7L, 12L, null)).thenReturn(Optional.of(
                new EmergencySnapshot("12:0", EmergencyStateResponse.normal(12L), false)));

        var result = mvc.perform(get(URL).header("Authorization", "Bearer expiring"))
                .andExpect(request().asyncStarted()).andReturn();
        result.getAsyncResult(5000);
        mvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("event:SYNC")));

        mvc.perform(get(URL).header("Authorization", "Bearer expiring"))
                .andExpect(status().isUnauthorized());
        verify(service).streamUpdate(7L, 12L, null);
    }

    @Test
    void authenticationStillRequiredForNewRequest() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtAuthenticationEntryPoint.class,
            EmergencyStreamController.class})
    static class Config {
        @Bean
        EmergencyService emergencyService() {
            return mock(EmergencyService.class);
        }

        @Bean
        UserRepository userRepository() {
            return mock(UserRepository.class);
        }

        @Bean
        JwtProvider jwtProvider() {
            return mock(JwtProvider.class);
        }
    }
}
