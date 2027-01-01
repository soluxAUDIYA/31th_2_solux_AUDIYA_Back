package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.emergency.controller.ManualSosController;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.emergency.service.ManualSosService;
import com.solux31th.audiya.domain.emergency.service.SosNotificationService;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.global.exception.GlobalExceptionHandler;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.BeanUtils;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ManualSosControllerTest {
    private static final String URL = "/trips/12/emergency/sos";
    private static final String HEADER = "Idempotency-Key";
    private final String key = UUID.randomUUID().toString();
    private final EntityManager em = mock(EntityManager.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final EmergencyEventLogRepository logs = mock(EmergencyEventLogRepository.class);
    private final Trip trip = mock(Trip.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var emergency = new EmergencyService(null, events, logs);
        var notifications = new SosNotificationService(mock(), null, null, null, logs, Runnable::run, new tools.jackson.databind.ObjectMapper(), mock());
        var service = new ManualSosService(em, emergency, events, logs, notifications, new JsonMapper());
        mvc = MockMvcBuilders.standaloneSetup(new ManualSosController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, null, List.of()));
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(trip);
        when(trip.getUserId()).thenReturn(7L);
        when(trip.getStatus()).thenReturn(TripStatus.IN_PROGRESS);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requiresAuthentication() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(post(URL).header(HEADER, key)).andExpect(status().isUnauthorized());
        verifyNoInteractions(events, logs);
    }

    @Test
    void rejectsMissingOrInvalidKey() throws Exception {
        mvc.perform(post(URL)).andExpect(status().isBadRequest());
        mvc.perform(post(URL).header(HEADER, "1-1-1-1-1")).andExpect(status().isBadRequest());
        verifyNoInteractions(events, logs);
    }

    @Test
    void hidesOtherOwnersAndDeletedTripsBehindSameNotFoundResponse() throws Exception {
        byte[] missing = mvc.perform(post("/trips/99/emergency/sos").header(HEADER, key))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP_NOT_FOUND"))
                .andReturn().getResponse().getContentAsByteArray();

        when(trip.getUserId()).thenReturn(8L);
        mvc.perform(post(URL).header(HEADER, key)).andExpect(status().isNotFound())
                .andExpect(content().bytes(missing));

        when(trip.getUserId()).thenReturn(7L);
        when(trip.getDeletedAt()).thenReturn(LocalDateTime.now());
        mvc.perform(post(URL).header(HEADER, key)).andExpect(status().isNotFound())
                .andExpect(content().bytes(missing));
        verifyNoInteractions(events, logs);
    }

    @Test
    void rejectsUnexpectedPayload() throws Exception {
        mvc.perform(post(URL).header(HEADER, key).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tripId\":42}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(events, logs);
    }

    @Test
    void rejectsEndedTrip() throws Exception {
        when(trip.getStatus()).thenReturn(TripStatus.COMPLETED);
        mvc.perform(post(URL).header(HEADER, key)).andExpect(status().isConflict());
        verifyNoInteractions(events);
    }

    @Test
    void rejectsKeyUsedForAnotherTrip() throws Exception {
        var saved = mock(EmergencyEventLog.class);
        when(saved.getDetail()).thenReturn("{\"tripId\":11}");
        when(logs.findBySourceEventKey("sos:7:" + key)).thenReturn(Optional.of(saved));

        mvc.perform(post(URL).header(HEADER, key))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        verifyNoInteractions(events);
    }

    @Test
    void reusesWatchAndReplaysOriginalResponse() throws Exception {
        var watch = BeanUtils.instantiateClass(EmergencyEvent.class);
        ReflectionTestUtils.setField(watch, "id", 41L);
        ReflectionTestUtils.setField(watch, "tripId", 12L);
        ReflectionTestUtils.setField(watch, "triggerType", "STOPPED");
        ReflectionTestUtils.setField(watch, "status", EmergencyEvent.Status.WATCH);
        when(events.findFirstByTripIdAndStatusInOrderByIdDesc(eq(12L), any())).thenReturn(Optional.of(watch));
        var first = mvc.perform(post(URL).header(HEADER, key).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.emergencyEventId").value(41))
                .andExpect(jsonPath("$.data.state").value("ESCALATED"))
                .andExpect(jsonPath("$.data.notificationStatus").value("UNAVAILABLE"))
                .andReturn().getResponse().getContentAsString();
        var saved = ArgumentCaptor.forClass(EmergencyEventLog.class);
        verify(logs, times(2)).save(saved.capture());
        when(logs.findBySourceEventKey("sos:7:" + key)).thenReturn(Optional.of(saved.getAllValues().getFirst()));
        mvc.perform(post(URL).header(HEADER, key))
                .andExpect(content().string(first));
        verify(events).saveAndFlush(watch);
        verify(logs, times(2)).save(any());
    }
}
