package com.solux31th.audiya.domain.emergency.controller;

import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.domain.emergency.service.EmergencyService;
import com.solux31th.audiya.domain.emergency.service.EmergencySnapshot;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.security.JwtProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Optional;

@Slf4j
@RestController
@RequiredArgsConstructor
public class EmergencyStreamController {

    private final EmergencyService service;
    private final JwtProvider jwt;
    private final UserRepository users;
    private final RequestAttributeSecurityContextRepository requestContexts =
            new RequestAttributeSecurityContextRepository();

    @GetMapping(value = "/trips/{tripId}/emergency/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribe(
            @AuthenticationPrincipal Long userId, @PathVariable Long tripId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastId,
            HttpServletRequest request, HttpServletResponse response) {
        if (authorization == null || !authorization.startsWith("Bearer ") || userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        var initial = service.streamUpdate(userId, tripId, null).orElseThrow();
        // SSE 완료 시 같은 요청의 비동기 디스패치에서도 최초 인증 정보를 복원한다.
        requestContexts.saveContext(SecurityContextHolder.getContext(), request, response);
        SseEmitter emitter = new SseEmitter(300_000L);
        Thread worker = Thread.ofVirtual().unstarted(() ->
                stream(emitter, userId, tripId, authorization.substring("Bearer ".length()), lastId, initial));
        emitter.onCompletion(worker::interrupt);
        emitter.onTimeout(() -> {
            worker.interrupt();
            emitter.complete();
        });
        emitter.onError(error -> worker.interrupt());
        worker.start();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no").body(emitter);
    }

    // SSE 전용 Accept 헤더로도 연결 전 오류는 공통 JSON 형식으로 전달한다.
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleError(BusinessException error) {
        return ResponseEntity.status(error.getErrorCode().getStatus()).contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(error.getErrorCode(), error.getMessage()));
    }

    @ExceptionHandler(AsyncRequestNotUsableException.class)
    public void disconnected() {
        // 이미 닫힌 SSE 연결에는 JSON 오류를 쓸 수 없다.
    }

    // 연결 이후에는 인증 필터가 다시 실행되지 않으므로 만료·비밀번호 변경·탈퇴를 확인한다.
    private boolean isCurrentUser(String token, Long userId) {
        return jwt.parse(token)
                .filter(claims -> userId.equals(claims.userId()))
                .flatMap(claims -> users.findActiveCredentialVersion(userId)
                        .filter(version -> version == claims.credentialVersion()))
                .isPresent();
    }

    private void stream(SseEmitter emitter, Long userId, Long tripId, String token, String cursor,
                        EmergencySnapshot initial) {
        boolean current = !initial.ended() && initial.id().equals(cursor);
        EmergencySnapshot previous = current ? initial : null;
        Optional<EmergencySnapshot> update = current ? Optional.empty() : Optional.of(initial);
        int idle = current ? 5 : 0;
        try {
            while (!Thread.currentThread().isInterrupted()) {
                if (update.isPresent()) {
                    EmergencySnapshot snapshot = update.get();
                    var events = snapshot.eventsSince(previous);
                    for (String event : events) {
                        String id = event.equals(events.getLast()) ? snapshot.id() : snapshot.id() + ":sos";
                        if (id.equals(cursor) && !snapshot.ended()) {
                            continue;
                        }
                        emitter.send(SseEmitter.event().id(id).name(event)
                                .data(snapshot.state(), MediaType.APPLICATION_JSON));
                    }
                    if (snapshot.ended()) {
                        break;
                    }
                    previous = snapshot;
                    cursor = snapshot.id();
                    if (!events.isEmpty()) {
                        idle = 0;
                    }
                }
                if (idle == 5) {
                    emitter.send(SseEmitter.event().comment("keep-alive"));
                    idle = 0;
                }
                idle++;
                Thread.sleep(1000);
                if (!isCurrentUser(token, userId)) {
                    break;
                }
                update = service.streamUpdate(userId, tripId, cursor);
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (IOException disconnected) {
            return;
        } catch (RuntimeException error) {
            log.warn("긴급 상태 스트림 종료: {}", error.getClass().getSimpleName());
        }
        emitter.complete();
    }
}
