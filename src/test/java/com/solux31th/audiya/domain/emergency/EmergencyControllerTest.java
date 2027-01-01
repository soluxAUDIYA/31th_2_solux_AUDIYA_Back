package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.controller.EmergencyController;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent.Status;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmergencyControllerTest {

    private static final String URL = "/trips/12/emergency";
    private static final Instant START = Instant.parse("2026-11-08T12:35:00Z");
    private final TripRepository trips = mock(TripRepository.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final EmergencyEventLogRepository logs = mock(EmergencyEventLogRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        EmergencyService service = new EmergencyService(trips, events, logs);
        mvc = MockMvcBuilders.standaloneSetup(new EmergencyController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, null, List.of()));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unauthenticated() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get(URL).header("X-User-Id", "7")).andExpect(status().isUnauthorized());
        verifyNoInteractions(trips, events, logs);
    }

    @Test
    void otherUsersTripReturnsSameResponseAsMissingTrip() throws Exception {
        byte[] missing = mvc.perform(get(URL)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andReturn().getResponse().getContentAsByteArray();
        trip(8L);
        mvc.perform(get(URL)).andExpect(status().isNotFound()).andExpect(content().bytes(missing));
        verifyNoInteractions(events, logs);
    }

    @Test
    void missingOrDeletedTrip() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isNotFound());
        when(trip(7L).getDeletedAt()).thenReturn(LocalDateTime.now());
        mvc.perform(get(URL)).andExpect(status().isNotFound());
        verifyNoInteractions(events, logs);
    }

    @Test
    void noActiveEvent() throws Exception {
        trip(7L);
        mvc.perform(get(URL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("NORMAL"))
                .andExpect(jsonPath("$.data.emergencyEventId").value(nullValue()))
                .andExpect(jsonPath("$.data.countdownEndsAt").value(nullValue()))
                .andExpect(jsonPath("$.data.triggerTypes").isEmpty())
                .andExpect(jsonPath("$.data.serverTime").exists());
        verifyNoInteractions(logs);
    }

    @Test
    void watchWithMultipleTriggers() throws Exception {
        activeEvent(Status.WATCH);
        List<EmergencyEventLog> history = List.of(log("OFF_ROUTE"), log("STOPPED"), log("CHECK_IN"));
        when(logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(41L)).thenReturn(history);
        mvc.perform(get(URL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("WATCH"))
                .andExpect(jsonPath("$.data.emergencyEventId").value(41))
                .andExpect(jsonPath("$.data.version").value(3))
                .andExpect(jsonPath("$.data.triggerTypes").value(contains("OFF_ROUTE", "STOPPED")))
                .andExpect(jsonPath("$.data.checkInStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.checkInRequestedAt").value(START.toString()))
                .andExpect(jsonPath("$.data.countdownEndsAt").value(START.plusSeconds(10).toString()));
    }

    @Test
    void escalatedAfterTimeout() throws Exception {
        activeEvent(Status.ESCALATED);
        List<EmergencyEventLog> history = List.of(log("CHECK_IN"), log("NO_RESPONSE"));
        when(logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(41L)).thenReturn(history);
        mvc.perform(get(URL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("ESCALATED"))
                .andExpect(jsonPath("$.data.checkInStatus").value("NO_RESPONSE"))
                .andExpect(jsonPath("$.data.countdownEndsAt").value(nullValue()))
                .andExpect(jsonPath("$.data.notificationStatus").value("UNKNOWN"));
    }

    private Trip trip(Long ownerId) {
        Trip trip = mock(Trip.class);
        when(trip.getUserId()).thenReturn(ownerId);
        when(trips.findById(12L)).thenReturn(Optional.of(trip));
        return trip;
    }

    private void activeEvent(Status status) {
        trip(7L);
        EmergencyEvent event = mock(EmergencyEvent.class);
        when(event.getId()).thenReturn(41L);
        when(event.getTripId()).thenReturn(12L);
        when(event.getVersion()).thenReturn(3L);
        when(event.getStatus()).thenReturn(status);
        when(event.getTriggerType()).thenReturn("OFF_ROUTE");
        when(event.getCheckInDeadlineAt()).thenReturn(START.plusSeconds(10));
        when(events.findFirstByTripIdAndStatusInOrderByIdDesc(12L, List.of(Status.WATCH, Status.ESCALATED)))
                .thenReturn(Optional.of(event));
    }

    private EmergencyEventLog log(String type) {
        EmergencyEventLog log = mock(EmergencyEventLog.class);
        when(log.getEventType()).thenReturn(type);
        when(log.getOccurredAt()).thenReturn(START);
        return log;
    }
}
