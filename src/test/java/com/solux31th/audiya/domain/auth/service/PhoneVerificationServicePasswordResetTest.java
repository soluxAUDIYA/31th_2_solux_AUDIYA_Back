package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationConfirmRequest;
import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationRequest;
import com.solux31th.audiya.domain.auth.dto.response.PhoneVerificationSendResponse;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.sms.SmsMessageType;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PhoneVerificationServicePasswordResetTest {

    private static final String PHONE = "01012345678";

    private final SmsService smsService = mock(SmsService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    @SuppressWarnings("unchecked")
    private final HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);

    private PhoneVerificationService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(redis.<Object, Object>opsForHash()).thenReturn(hashOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        // 카운터 스크립트는 1을 돌려준다 (한도 안쪽)
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(1L);
        when(smsService.send(any())).thenReturn(SmsSendResult.success("msg-1"));
        service = new PhoneVerificationService(smsService, userRepository, redis);
    }

    @Test
    void 가입된_번호면_재설정_인증번호를_보낸다() {
        when(userRepository.findByPhoneNumberAndDeletedAtIsNull(PHONE)).thenReturn(Optional.of(user()));

        service.sendPasswordResetCode(new PhoneVerificationRequest(PHONE), "1.1.1.1");

        ArgumentCaptor<SmsSendRequest> captor = ArgumentCaptor.forClass(SmsSendRequest.class);
        verify(smsService).send(captor.capture());
        assertThat(captor.getValue().type()).isEqualTo(SmsMessageType.PASSWORD_RESET_OTP);
        verify(hashOps).putAll(eq("otp:reset:" + PHONE), anyMap());
    }

    @Test
    void 가입되지_않은_번호도_같은_성공_응답을_주고_문자는_보내지_않는다() {
        when(userRepository.findByPhoneNumberAndDeletedAtIsNull(PHONE))
                .thenReturn(Optional.of(user()), Optional.empty());

        PhoneVerificationSendResponse registered = service.sendPasswordResetCode(new PhoneVerificationRequest(PHONE), "1.1.1.1");
        PhoneVerificationSendResponse unregistered = service.sendPasswordResetCode(new PhoneVerificationRequest(PHONE), "1.1.1.1");

        assertThat(unregistered).isEqualTo(registered);
        verify(smsService, org.mockito.Mockito.times(1)).send(any());
        // 재전송 잠금은 가입 여부와 관계없이 똑같이 건다
        verify(valueOps, org.mockito.Mockito.times(2))
                .setIfAbsent(startsWith("otp:reset:resend:"), anyString(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void 가입되지_않은_번호의_확인은_CODE_EXPIRED로_가입_여부를_숨긴다() {
        // 저장된 인증번호가 없으므로 확인 스크립트는 만료(1)를 돌려준다
        when(redis.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);

        assertThatThrownBy(() -> service.confirmPasswordResetCode(new PhoneVerificationConfirmRequest(PHONE, "123456")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(AuthErrorCode.CODE_EXPIRED);
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void 인증번호가_맞으면_10분짜리_재설정_토큰을_발급한다() {
        when(redis.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(0L);
        when(userRepository.findByPhoneNumberAndDeletedAtIsNull(PHONE)).thenReturn(Optional.of(user()));

        var response = service.confirmPasswordResetCode(new PhoneVerificationConfirmRequest(PHONE, "123456"));

        assertThat(response.resetToken()).isNotBlank();
        assertThat(response.expiresInSeconds()).isEqualTo(600);
        verify(valueOps).set(startsWith("reset:token:"), eq("1"), eq(Duration.ofMinutes(10)));
    }

    private User user() {
        User user = User.builder().name("김다은").nickname("daeun").password("hash").phoneNumber(PHONE).build();
        org.springframework.test.util.ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }
}
