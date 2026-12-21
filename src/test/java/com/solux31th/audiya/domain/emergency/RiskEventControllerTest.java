package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.controller.RiskEventController;
import com.solux31th.audiya.domain.emergency.dto.RiskEventResponse;
import com.solux31th.audiya.domain.emergency.service.RiskEventService;
import com.solux31th.audiya.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RiskEventControllerTest {
    private static final String BODY = """
            {"eventId":"risk-1","type":"OFF_ROUTE","reason":"경로 이탈",
             "occurredAt":"2026-11-08T21:35:00+09:00"}
            """;
    private final RiskEventService service = mock(RiskEventService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new RiskEventController(service, "trip-test"))
            .setControllerAdvice(new GlobalExceptionHandler())
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post("/emergencies/trips/12/risk-events").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void acceptsTripEvent() throws Exception {
        when(service.receive(eq(12L), any())).thenReturn(new RiskEventResponse("risk-1", true, false, 41L, "WATCH"));
        mvc.perform(request(BODY).header("Authorization", "Bearer trip-test"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.emergencyEventId").value(41))
                .andExpect(jsonPath("$.data.state").value("WATCH"));
    }

    @Test
    void rejectsMissingOrInvalidToken() throws Exception {
        mvc.perform(request(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(request(BODY).header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void memberCannotSendTripEvents() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, null, List.of()));
        mvc.perform(request(BODY).header("Authorization", "Bearer member")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidPayload() throws Exception {
        for (String invalid : List.of("{}", BODY.replace("OFF_ROUTE", "MANUAL_SOS"),
                BODY.replace("경로 이탈", " "), BODY.replace("2026-11", "invalid"))) {
            mvc.perform(request(invalid).header("Authorization", "Bearer trip-test")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void storageFailureIsNotAcknowledged() throws Exception {
        when(service.receive(eq(12L), any())).thenThrow(new DataAccessResourceFailureException("unavailable"));
        mvc.perform(request(BODY).header("Authorization", "Bearer trip-test"))
                .andExpect(status().isServiceUnavailable());
    }
}
