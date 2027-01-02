package com.solux31th.audiya.domain.emergency;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent.Status;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyReleaseService;
import com.solux31th.audiya.domain.emergency.service.SosResolutionNotificationService;
import com.solux31th.audiya.domain.emergency.controller.EmergencyReleaseController;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.global.exception.BusinessException;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmergencyReleaseControllerTest {

    private static final String URL = "/trips/12/emergency/41/release";
    private static final String HEADER = "Idempotency-Key";
    private static final String BODY = "{\"expectedVersion\":3,\"releaseMethod\":\"BUTTON\"}";
    private final String key = UUID.randomUUID().toString();
    private final EntityManager em = mock(EntityManager.class);
    private final EmergencyEventRepository events = mock(EmergencyEventRepository.class);
    private final EmergencyEventLogRepository logs = mock(EmergencyEventLogRepository.class);
    private final EmergencyEvent event = BeanUtils.instantiateClass(EmergencyEvent.class);
    private final Trip trip = mock(Trip.class);
    private final SosResolutionNotificationService resolutionNotifications = mock(SosResolutionNotificationService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var service = new EmergencyReleaseService(em, events, logs, new JsonMapper(), resolutionNotifications);
        mvc = MockMvcBuilders.standaloneSetup(new EmergencyReleaseController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(7L, null, List.of()));
        when(em.find(User.class, 7L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(mock(User.class));
        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(trip);
        when(trip.getUserId()).thenReturn(7L);
        ReflectionTestUtils.setField(event, "id", 41L);
        ReflectionTestUtils.setField(event, "tripId", 12L);
        ReflectionTestUtils.setField(event, "version", 3L);
        ReflectionTestUtils.setField(event, "status", Status.WATCH);
        ReflectionTestUtils.setField(event, "checkInDeadlineAt", Instant.now().plusSeconds(60));
        when(events.findById(41L)).thenReturn(Optional.of(event));
        when(events.findFirstByTripIdAndStatusInOrderByIdDesc(12L, List.of(Status.WATCH, Status.ESCALATED)))
                .thenReturn(Optional.of(event));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequestBuilder request(String body) {
        return post(URL).header(HEADER, key).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void successAndReplay() throws Exception {
        var first = mvc.perform(request(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("NORMAL"))
                .andExpect(jsonPath("$.data.incidentStatus").value("RESOLVED"))
                .andExpect(jsonPath("$.data.checkInStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.notificationStatus").value("NOT_REQUESTED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(event.getResolutionReason()).isEqualTo("USER_CANCEL");
        assertThat(event.getCheckInDeadlineAt()).isNull();
        var captor = ArgumentCaptor.forClass(EmergencyEventLog.class);
        verify(logs).save(captor.capture());
        var log = captor.getValue();
        assertThat(log.getNewStatus()).isEqualTo(Status.RESOLVED);
        assertThat(log.getOccurredAt()).isEqualTo(event.getResolvedAt());
        var order = inOrder(em, logs);
        order.verify(em).find(User.class, 7L, LockModeType.PESSIMISTIC_WRITE);
        order.verify(logs).findBySourceEventKey(log.getSourceEventKey());
        when(logs.findBySourceEventKey(log.getSourceEventKey())).thenReturn(Optional.of(log));
        mvc.perform(request(BODY)).andExpect(status().isOk()).andExpect(content().string(first));
        mvc.perform(request(BODY.replace("3", "4"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        verify(logs).save(any());
        verify(events).flush();
    }

    @Test
    void invalidInput() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IDEMPOTENCY_KEY"));
        mvc.perform(request(BODY.replace("BUTTON", "VOICE"))).andExpect(status().isBadRequest());
        mvc.perform(request(BODY.replace("3", "-1"))).andExpect(status().isBadRequest());
        verifyNoInteractions(logs);
    }

    @Test
    void hidesOtherOwnersAndDeletedTripsBehindSameNotFoundResponse() throws Exception {
        when(trip.getUserId()).thenReturn(8L);
        byte[] other = mvc.perform(request(BODY)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP_NOT_FOUND"))
                .andReturn().getResponse().getContentAsByteArray();

        when(trip.getUserId()).thenReturn(7L);
        when(trip.getDeletedAt()).thenReturn(LocalDateTime.now());
        mvc.perform(request(BODY)).andExpect(status().isNotFound()).andExpect(content().bytes(other));

        when(em.find(Trip.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(null);
        mvc.perform(request(BODY)).andExpect(status().isNotFound()).andExpect(content().bytes(other));
        verifyNoInteractions(events, logs);
    }

    @Test
    void unauthenticated() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(request(BODY)).andExpect(status().isUnauthorized());
        verifyNoInteractions(em, events, logs);
    }

    @Test
    void eventOutsideTrip() throws Exception {
        ReflectionTestUtils.setField(event, "tripId", 13L);
        mvc.perform(request(BODY)).andExpect(status().isNotFound());
        verify(logs, never()).save(any());
    }

    @Test
    void oldEventCannotReleaseCurrentEvent() throws Exception {
        when(events.findFirstByTripIdAndStatusInOrderByIdDesc(12L, List.of(Status.WATCH, Status.ESCALATED)))
                .thenReturn(Optional.of(mock(EmergencyEvent.class)));
        mvc.perform(request(BODY)).andExpect(status().isConflict());
        verify(logs, never()).save(any());
    }

    @Test
    void rejectsWrongVersionExpiredOrResolved() throws Exception {
        mvc.perform(request(BODY.replace("3", "2"))).andExpect(status().isConflict());
        ReflectionTestUtils.setField(event, "checkInDeadlineAt", Instant.EPOCH);
        mvc.perform(request(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEADLINE_PASSED"));
        ReflectionTestUtils.setField(event, "status", Status.RESOLVED);
        mvc.perform(request(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RELEASE_CONFLICT"));
        verify(logs, never()).save(any());
    }

    @Test
    void escalatedEventCanBeReleasedAndReplayDoesNotRepeatSideEffects() throws Exception {
        event.escalate(Instant.now());
        when(resolutionNotifications.prepare(event)).thenReturn("QUEUED");
        var first = mvc.perform(request(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.incidentStatus").value("RESOLVED"))
                .andExpect(jsonPath("$.data.notificationStatus").value("QUEUED"))
                .andReturn().getResponse().getContentAsString();
        var captor = ArgumentCaptor.forClass(EmergencyEventLog.class);
        verify(logs).save(captor.capture());
        var receipt = captor.getValue();
        assertThat(receipt.getPreviousStatus()).isEqualTo("ESCALATED");
        assertThat(event.getResolutionReason()).isEqualTo("USER_CANCEL");
        when(logs.findBySourceEventKey(receipt.getSourceEventKey())).thenReturn(Optional.of(receipt));
        mvc.perform(request(BODY)).andExpect(status().isOk()).andExpect(content().string(first));
        mvc.perform(post(URL).header(HEADER, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isConflict());
        verify(logs).save(any());
        verify(events).flush();
        verify(resolutionNotifications).prepare(event);
    }

    @Test
    void deadlineIsExclusive() {
        assertThatThrownBy(() -> event.releaseByButton(3L, event.getCheckInDeadlineAt()))
                .isInstanceOf(BusinessException.class);
        assertThat(event.getStatus()).isEqualTo(Status.WATCH);
    }
}
