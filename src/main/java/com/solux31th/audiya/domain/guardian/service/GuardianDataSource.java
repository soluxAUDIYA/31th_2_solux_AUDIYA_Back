package com.solux31th.audiya.domain.guardian.service;

import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEvent;
import com.solux31th.audiya.domain.emergency.entity.EmergencyEventLog;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventLogRepository;
import com.solux31th.audiya.domain.emergency.repository.EmergencyEventRepository;
import com.solux31th.audiya.domain.guardian.dto.GuardianAlertResponse;
import com.solux31th.audiya.domain.guardian.dto.GuardianReportResponse;
import com.solux31th.audiya.domain.guardian.dto.GuardianSituationResponse;
import com.solux31th.audiya.domain.guardian.entity.GuardianAccessToken;
import com.solux31th.audiya.domain.guardian.exception.GuardianErrorCode;
import com.solux31th.audiya.domain.guardian.repository.GuardianLocationRepository;
import com.solux31th.audiya.domain.route.repository.RouteRepository;
import com.solux31th.audiya.domain.trip.entity.Trip;
import com.solux31th.audiya.domain.trip.entity.TripStatus;
import com.solux31th.audiya.domain.trip.repository.TripReportRepository;
import com.solux31th.audiya.domain.trip.repository.TripRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GuardianDataSource implements GuardianQuerySource, GuardianReportSource {
    private final TripRepository trips;
    private final UserRepository users;
    private final EmergencyEventRepository events;
    private final EmergencyEventLogRepository logs;
    private final GuardianLocationRepository locations;
    private final TripReportRepository reports;
    private final RouteRepository routes;
    private final ObjectMapper mapper;

    @Value("${app.emergency.trip-zone:Asia/Seoul}")
    private ZoneId tripZone;

    @Override
    public GuardianAlertResponse getCurrentAlert(GuardianAccessToken token) {
        Trip trip = trip(token);
        User user = owner(trip);
        var summaryUser = new GuardianAlertResponse.User(user.getName());
        if ("TRIP_REPORT".equals(token.getPurpose())) {
            requireReport(token);
            if (trip.getStatus() != TripStatus.COMPLETED) {
                throw new BusinessException(GuardianErrorCode.TRIP_NOT_COMPLETED);
            }
            return new GuardianAlertResponse("ARRIVAL", summaryUser, null, location(trip, null),
                    trip.getStatus().name(), List.of("REPORT"));
        }
        EmergencyEvent event = emergency(token);
        var facts = facts(event, logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(event.getId()));
        return new GuardianAlertResponse("SOS", summaryUser,
                new GuardianAlertResponse.Emergency(event.getStatus().name(), facts.triggers(),
                        facts.checkInStatus(), event.getEscalatedAt()),
                location(trip, event), trip.getStatus().name(), List.of("SITUATION"));
    }

    @Override
    public GuardianSituationResponse getSituation(GuardianAccessToken token, String cursor, int limit) {
        if (limit < 1 || limit > 100 || (cursor != null && (cursor.isBlank() || cursor.length() > 512))) {
            throw new BusinessException(GuardianErrorCode.INVALID_PAGINATION);
        }
        Trip trip = trip(token);
        EmergencyEvent event = emergency(token);
        User user = owner(trip);
        List<EmergencyEventLog> history = logs.findByEmergencyEventIdOrderByOccurredAtAscIdAsc(event.getId());
        int start = cursor == null ? 0 : cursorStart(event.getId(), history, cursor);
        int end = Math.min(history.size(), start + limit);
        var timeline = history.subList(start, end).stream()
                .map(log -> new GuardianSituationResponse.TimelineItem(log.getId(), log.getEventType(), log.getOccurredAt()))
                .toList();
        String next = end < history.size() ? cursor(event.getId(), history.get(end - 1).getId()) : null;
        var facts = facts(event, history);
        return new GuardianSituationResponse(new GuardianSituationResponse.User(user.getName(), user.getPhoneNumber()),
                trip.getStatus().name(),
                new GuardianSituationResponse.Emergency(event.getId(), event.getStatus().name(),
                        facts.triggers(), facts.checkInStatus(), event.getResolutionReason()),
                location(trip, event), timeline, next);
    }

    @Override
    public ReportResult getReport(GuardianAccessToken token) {
        requireReport(token);
        Trip trip = trips.findById(token.getTripId()).filter(t -> !t.isDeleted()).orElse(null);
        if (trip == null) {
            return new ReportResult(Status.NOT_FOUND, null);
        }
        if (trip.getStatus() != TripStatus.COMPLETED) {
            return new ReportResult(Status.NOT_COMPLETED, null);
        }
        var report = reports.findByTripId(token.getTripId()).orElse(null);
        if (report == null) {
            return new ReportResult(Status.PENDING, null);
        }
        var route = selectedRoute(token.getTripId());
        var arrivedAt = report.getArrivedAt() == null ? trip.getEndedAt() : report.getArrivedAt();
        var response = new GuardianReportResponse(
                new GuardianReportResponse.User(owner(trip).getName()), trip.getStatus().name(),
                instant(arrivedAt), null, route,
                new GuardianReportResponse.Report(asLong(report.getTotalDuration()), asLong(report.getTotalDistance()),
                        null, null),
                null, new GuardianReportResponse.DataStatus(route == null ? "NOT_PROVIDED" : "AVAILABLE", "NOT_PROVIDED"));
        return new ReportResult(Status.READY, response);
    }

    private Trip trip(GuardianAccessToken token) {
        if (token == null || token.getTripId() == null) {
            throw new BusinessException(GuardianErrorCode.FORBIDDEN_SCOPE);
        }
        return trips.findById(token.getTripId()).filter(t -> !t.isDeleted())
                .orElseThrow(() -> new BusinessException(GuardianErrorCode.TRIP_NOT_FOUND));
    }

    private User owner(Trip trip) {
        return users.findById(trip.getUserId()).filter(user -> user.getDeletedAt() == null)
                .orElseThrow(() -> new BusinessException(GuardianErrorCode.FORBIDDEN_SCOPE));
    }

    private EmergencyEvent emergency(GuardianAccessToken token) {
        if (!"EMERGENCY".equals(token.getPurpose()) || token.getEmergencyEventId() == null) {
            throw new BusinessException(GuardianErrorCode.FORBIDDEN_SCOPE);
        }
        var event = events.findById(token.getEmergencyEventId())
                .orElseThrow(() -> new BusinessException(GuardianErrorCode.EMERGENCY_NOT_FOUND));
        if (!token.getTripId().equals(event.getTripId()) || event.getEscalatedAt() == null) {
            throw new BusinessException(GuardianErrorCode.FORBIDDEN_SCOPE);
        }
        return event;
    }

    private void requireReport(GuardianAccessToken token) {
        if (token == null || token.getTripId() == null || !"TRIP_REPORT".equals(token.getPurpose())
                || token.getEmergencyEventId() != null) {
            throw new BusinessException(GuardianErrorCode.FORBIDDEN_SCOPE);
        }
    }

    // 종료 이후에 기록된 위치는 이전 SOS 링크로 노출하지 않는다.
    private GuardianAlertResponse.Location location(Trip trip, EmergencyEvent event) {
        LocalDateTime cutoff = LocalDateTime.now(tripZone);
        if (trip.getStatus() == TripStatus.COMPLETED || trip.getStatus() == TripStatus.CANCELLED) {
            if (trip.getEndedAt() == null) return null;
            if (trip.getEndedAt().isBefore(cutoff)) cutoff = trip.getEndedAt();
        }
        if (event != null && event.getStatus() == EmergencyEvent.Status.RESOLVED) {
            if (event.getResolvedAt() == null) return null;
            LocalDateTime resolved = LocalDateTime.ofInstant(event.getResolvedAt(), tripZone);
            if (resolved.isBefore(cutoff)) cutoff = resolved;
        }
        return locations.findLatest(trip.getId(), cutoff)
                .map(p -> new GuardianAlertResponse.Location(p.getLatitude(), p.getLongitude(),
                        instant(p.getRecordedAt()), null, null, "UNKNOWN"))
                .orElse(null);
    }

    private Facts facts(EmergencyEvent event, List<EmergencyEventLog> history) {
        var triggers = new LinkedHashSet<String>();
        if (event.getTriggerType() != null) triggers.add(event.getTriggerType());
        String checkIn = null;
        for (var log : history) {
            switch (log.getEventType()) {
                case "SCREAM", "KEYWORD_DANGER", "OFF_ROUTE", "STOPPED", "MANUAL_SOS" -> triggers.add(log.getEventType());
                case "CHECK_IN" -> checkIn = "PENDING";
                case "NO_RESPONSE" -> checkIn = "NO_RESPONSE";
                case "SAFE_RESPONSE", "KEYWORD_RELEASE" -> checkIn = "CONFIRMED";
            }
        }
        return new Facts(List.copyOf(triggers), checkIn);
    }

    private int cursorStart(Long eventId, List<EmergencyEventLog> history, String supplied) {
        for (int i = 0; i < history.size(); i++) {
            if (cursor(eventId, history.get(i).getId()).equals(supplied)) return i + 1;
        }
        throw new BusinessException(GuardianErrorCode.INVALID_PAGINATION);
    }

    private String cursor(Long eventId, Long logId) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                (eventId + ":" + logId).getBytes(StandardCharsets.UTF_8));
    }

    private GuardianReportResponse.Route selectedRoute(Long tripId) {
        var selected = routes.findByTripIdAndSelectedTrue(tripId).orElse(null);
        if (selected == null || selected.getPath() == null) return null;
        try {
            var root = mapper.readTree(selected.getPath());
            if (root == null || !root.isArray() || root.size() < 2) return null;
            var path = new ArrayList<List<BigDecimal>>();
            for (var point : root) {
                if (!point.isArray() || point.size() != 2 || !point.get(0).isNumber() || !point.get(1).isNumber()) {
                    return null;
                }
                var longitude = point.get(0).decimalValue();
                var latitude = point.get(1).decimalValue();
                if (longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0
                        || latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0) return null;
                path.add(List.of(longitude, latitude));
            }
            return new GuardianReportResponse.Route(List.copyOf(path), "SELECTED");
        } catch (JacksonException ex) {
            return null;
        }
    }

    private Instant instant(LocalDateTime time) {
        return time == null ? null : time.atZone(tripZone).toInstant();
    }

    private Long asLong(Integer value) {
        return value == null ? null : value.longValue();
    }

    private record Facts(List<String> triggers, String checkInStatus) {}
}
