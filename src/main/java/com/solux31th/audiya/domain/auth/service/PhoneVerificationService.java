package com.solux31th.audiya.domain.auth.service;

import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationConfirmRequest;
import com.solux31th.audiya.domain.auth.dto.request.PhoneVerificationRequest;
import com.solux31th.audiya.domain.auth.dto.response.PhoneVerificationSendResponse;
import com.solux31th.audiya.domain.auth.dto.response.ResetTokenResponse;
import com.solux31th.audiya.domain.auth.dto.response.VerificationTokenResponse;
import com.solux31th.audiya.domain.auth.entity.User;
import com.solux31th.audiya.domain.auth.exception.AuthErrorCode;
import com.solux31th.audiya.domain.auth.redis.RedisKey;
import com.solux31th.audiya.domain.auth.repository.UserRepository;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.sms.SmsMessageType;
import com.solux31th.audiya.global.sms.SmsSendRequest;
import com.solux31th.audiya.global.sms.SmsSendResult;
import com.solux31th.audiya.global.sms.SmsService;
import com.solux31th.audiya.global.util.CryptoUtil;
import com.solux31th.audiya.domain.contact.dto.request.ContactVerificationSendRequest;
import com.solux31th.audiya.domain.contact.dto.response.ContactVerificationSendResponse;
import com.solux31th.audiya.domain.contact.dto.request.ContactVerificationConfirmRequest;
import com.solux31th.audiya.domain.contact.dto.response.ContactVerificationTokenResponse;
import com.solux31th.audiya.domain.contact.exception.ContactException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// 전화번호 인증 (가입, 비밀번호 재설정의 인증번호 발송, 확인)
// Redis 저장 구조
// - 인증번호: Hash {code: 해시, fails: 실패 횟수}, 3분 (용도별로 키가 다르다)
// - 재전송 잠금: 30초 (용도별)
// - 번호별 일일 발송 횟수: 24시간 (용도 구분 없이 합산)
// - IP별 요청 횟수: 1시간 (용도 구분 없이 합산)
// - 가입 인증 완료 토큰: 키는 토큰 해시, 값은 인증된 전화번호, 30분
// - 비밀번호 재설정 토큰: 키는 토큰 해시, 값은 "userId:비밀번호 버전", 10분, 1회용
@Slf4j
@Service
@RequiredArgsConstructor
public class PhoneVerificationService {

    private static final Duration CODE_TTL = Duration.ofMinutes(3);
    private static final Duration RESEND_INTERVAL = Duration.ofSeconds(30);
    private static final Duration DAILY_WINDOW = Duration.ofHours(24);
    private static final Duration IP_WINDOW = Duration.ofHours(1);
    private static final Duration VERIFIED_TOKEN_TTL = Duration.ofMinutes(30);
    private static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(10);
    private static final Duration CONTACT_VERIFIED_TOKEN_TTL = Duration.ofMinutes(30);
    private static final Duration CONTACT_USER_WINDOW = Duration.ofHours(1);
    private static final int CONTACT_USER_LIMIT = 20;
    private static final int DAILY_LIMIT = 10;
    private static final int IP_LIMIT = 20;
    private static final int MAX_FAILS = 5;

    private static final String FIELD_CODE = "code";
    private static final String FIELD_FAILS = "fails";

    // 확인 스크립트 결과 코드
    private static final long RESULT_SUCCESS = 0;
    private static final long RESULT_EXPIRED = 1;
    private static final long RESULT_MISMATCH = 2;
    private static final long RESULT_EXCEEDED = 3;

    // 횟수를 올리고, 유효시간이 없는 키에는 유효시간을 붙인다 (한 번에 실행되므로 만료 없는 카운터가 남지 않는다)
    // KEYS[1]: 카운터 키, ARGV[1]: 유효시간(밀리초)
    private static final RedisScript<Long> INCREMENT_WITH_TTL_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if redis.call('PTTL', KEYS[1]) == -1 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    // 저장된 인증번호가 이 발송에서 저장한 값일 때만 지운다 (확인과 삭제를 한 번에 처리한다)
    // 발송이 늦어지는 사이 재전송으로 새 인증번호가 저장됐다면, 늦게 실패한 이전 발송이 그 값을 지우지 않게 한다
    // KEYS[1]: 인증번호 키, ARGV[1]: 이 발송에서 저장한 인증번호 해시
    private static final RedisScript<Long> DELETE_IF_SAME_CODE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'code') == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    // 인증번호 확인을 Redis에서 한 번에 처리한다 (존재 확인, 횟수 확인, 비교, 삭제)
    // KEYS[1]: 인증번호 키, ARGV[1]: 입력한 인증번호의 해시, ARGV[2]: 최대 실패 횟수
    // 반환: 0 성공, 1 만료, 2 불일치, 3 횟수 초과
    private static final RedisScript<Long> VERIFY_SCRIPT = new DefaultRedisScript<>("""
            local code = redis.call('HGET', KEYS[1], 'code')
            local fails = redis.call('HGET', KEYS[1], 'fails')
            if not code or not fails then
                redis.call('DEL', KEYS[1])
                return 1
            end
            if tonumber(fails) >= tonumber(ARGV[2]) then
                return 3
            end
            if code == ARGV[1] then
                redis.call('DEL', KEYS[1])
                return 0
            end
            local failed = redis.call('HINCRBY', KEYS[1], 'fails', 1)
            if failed >= tonumber(ARGV[2]) then
                redis.call('DEL', KEYS[1])
                return 3
            end
            return 2
            """, Long.class);

    // 인증번호 용도별 키와 문자 내용
    // hideRegistration: 가입 여부를 숨기는 용도. 발송 실패와 인증 실패를 가입되지 않은 번호와 같은 응답으로 돌려준다
    private enum Purpose {
        SIGNUP(SmsMessageType.SIGNUP_OTP,
                "[어디야] 인증번호는 %s입니다. 3분 안에 입력해 주세요.", false),
        PASSWORD_RESET(SmsMessageType.PASSWORD_RESET_OTP, 
                "[어디야] 비밀번호 재설정 인증번호는 %s입니다. 3분 안에 입력해 주세요.", true),
        CONTACT(SmsMessageType.GUARDIAN_OTP,
                "[어디야] 비상연락처 인증번호는 %s입니다. 3분 안에 입력해 주세요.", false );

        private final SmsMessageType messageType;
        private final String messageFormat;
        private final boolean hideRegistration;

        Purpose(SmsMessageType messageType, String messageFormat, boolean hideRegistration) {
            this.messageType = messageType;
            this.messageFormat = messageFormat;
            this.hideRegistration = hideRegistration;
        }
    }

    private final SmsService smsService;
    private final UserRepository userRepository;
    private final StringRedisTemplate redis;

    // 가입 인증번호 발송
    public PhoneVerificationSendResponse sendSignupCode(PhoneVerificationRequest request, String clientIp) {
        String phone = request.phoneNumber();
        checkIpLimit(clientIp);

        // 이미 가입된 번호는 거절
        if (userRepository.existsByPhoneNumber(phone)) {
            throw new BusinessException(AuthErrorCode.PHONE_ALREADY_REGISTERED);
        }

        return sendCode(phone, Purpose.SIGNUP, true);
    }

    // 가입 인증번호 확인 -> 인증 완료 토큰 발급
    public VerificationTokenResponse confirmSignupCode(PhoneVerificationConfirmRequest request) {
        String phone = request.phoneNumber();
        verifyCode(Purpose.SIGNUP, phone, request.code());

        // 여기까지 오면 인증번호가 맞고 이미 삭제된 상태이며, 이 요청만 도달한다
        // 인증 완료 토큰은 이 전화번호에 묶어서 저장한다 (원문 대신 해시를 키로 사용)
        String token = CryptoUtil.randomToken();
        redis.opsForValue().set(RedisKey.signupVerified(CryptoUtil.sha256Hex(token)), phone, VERIFIED_TOKEN_TTL);

        return new VerificationTokenResponse(token, (int) VERIFIED_TOKEN_TTL.toSeconds());
    }

    // 비밀번호 재설정 인증번호 발송
    // 가입되지 않은 번호(탈퇴 포함)도 같은 성공 응답을 주고 문자만 보내지 않는다 (가입 여부를 알아낼 수 없게 한다)
    // 요청 횟수 제한과 재전송 잠금도 똑같이 적용해서, 429 응답 여부로도 가입 여부가 드러나지 않게 한다
    public PhoneVerificationSendResponse sendPasswordResetCode(PhoneVerificationRequest request, String clientIp) {
        String phone = request.phoneNumber();
        checkIpLimit(clientIp);

        boolean registered = userRepository.findByPhoneNumberAndDeletedAtIsNull(phone).isPresent();
        return sendCode(phone, Purpose.PASSWORD_RESET, registered);
    }

    // 비밀번호 재설정 인증번호 확인 -> 재설정 토큰 발급
    // 만료, 불일치, 횟수 초과를 모두 RESET_CODE_INVALID로 응답한다
    // 가입되지 않은 번호는 저장된 인증번호가 없어서 항상 실패하므로, 실패 원인이 다르면 가입 여부가 드러난다
    // 실패 횟수 제한은 내부에서 그대로 적용된다
    public ResetTokenResponse confirmPasswordResetCode(PhoneVerificationConfirmRequest request) {
        String phone = request.phoneNumber();
        verifyCode(Purpose.PASSWORD_RESET, phone, request.code());

        // 발송 이후에 탈퇴한 경우도 가입되지 않은 번호와 같은 응답을 준다
        Optional<User> user = userRepository.findByPhoneNumberAndDeletedAtIsNull(phone);
        if (user.isEmpty()) {
            throw new BusinessException(AuthErrorCode.RESET_CODE_INVALID);
        }

        // 재설정 토큰은 userId와 지금 비밀번호 버전에 묶어서 저장한다 (원문 대신 해시를 키로 사용)
        // 이 토큰이나 다른 토큰으로 비밀번호가 바뀌면 버전이 달라져서, 남은 재설정 토큰은 모두 쓸 수 없다
        String token = CryptoUtil.randomToken();
        redis.opsForValue().set(RedisKey.resetToken(CryptoUtil.sha256Hex(token)),
                PasswordResetService.ResetTokenValue.format(user.get().getId(), user.get().getCredentialVersion()),
                RESET_TOKEN_TTL);

        return new ResetTokenResponse(token, (int) RESET_TOKEN_TTL.toSeconds());
    }

    // IP별 요청 횟수 제한: 번호를 바꿔가며 요청하는 대량 발송을 막는다
    private void checkIpLimit(String clientIp) {
        if (incrementWithExpire(RedisKey.smsIp(clientIp), IP_WINDOW) > IP_LIMIT) {
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }
    }

    // 비상연락처 사용자별 제한 검사
    private void checkContactUserLimit(Long userId) {
        long count = incrementWithExpire(
            RedisKey.contactSmsUser(userId),
            CONTACT_USER_WINDOW
        );
    
        if (count > CONTACT_USER_LIMIT) {
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }
    }

    // 인증 용도에 맞게 서버에서 만든 Redis 키 전달
    private record OtpKeys(
        String otpKey,
        String resendKey
    ) {}

    // 로그인 유저 ID 없이 사용하는 가입, 비밀번호 재설정용 키
    private OtpKeys createPhoneOtpKeys(Purpose purpose, String phone) {
        return switch (purpose) {
            case SIGNUP -> new OtpKeys(
                RedisKey.signupOtp(phone),
                RedisKey.signupResend(phone)
            );
            case PASSWORD_RESET -> new OtpKeys(
                RedisKey.resetOtp(phone),
                RedisKey.resetResend(phone)
            );
            // 호출 방지용
            case CONTACT -> throw new IllegalArgumentException(
                "연락처 인증은 사용자 ID가 포함된 Redis 키를 전달해야 합니다."
            );
        };
    }

    // 기존 호출을 받아 Redis 키를 준비
    private PhoneVerificationSendResponse sendCode(String phone, Purpose purpose, boolean deliver) {
        // keys 생성
        OtpKeys keys = createPhoneOtpKeys(purpose, phone);
        
        return sendCode(phone, purpose, deliver, keys); 
    }

    // 전달받은 키로 실제 발송 처리(keys를 추가 인자로 받음)
    // 재전송 잠금과 일일 한도를 확인한 뒤 인증번호를 저장하고 문자를 보낸다
    // deliver가 false면 잠금과 횟수만 적용하고 인증번호 저장과 발송은 하지 않는다
    private PhoneVerificationSendResponse sendCode(String phone, Purpose purpose, boolean deliver, OtpKeys keys) {        
        // 재전송 잠금: 이미 있으면 30초가 지나지 않은 것
        String resendKey = keys.resendKey(); // 변경
        Boolean locked = redis.opsForValue().setIfAbsent(resendKey, "1", RESEND_INTERVAL);
        if (!Boolean.TRUE.equals(locked)) {
            throw new BusinessException(AuthErrorCode.SMS_RESEND_TOO_SOON);
        }

        // 번호별 일일 한도: 발송 전에 횟수를 먼저 확보해서 동시 요청이 한도를 넘지 못하게 한다
        String dailyKey = RedisKey.smsDaily(phone);
        if (incrementWithExpire(dailyKey, DAILY_WINDOW) > DAILY_LIMIT) {
            redis.opsForValue().decrement(dailyKey);
            redis.delete(resendKey);
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }

        PhoneVerificationSendResponse response =
                new PhoneVerificationSendResponse((int) CODE_TTL.toSeconds(), (int) RESEND_INTERVAL.toSeconds());
        if (!deliver) {
            return response;
        }

        // 인증번호와 실패 횟수를 한 번에 저장한다 (기존 값은 덮어쓴다)
        String otpKey = keys.otpKey(); // 변경 
        String code = CryptoUtil.randomCode6();
        String codeHash = hashCode(phone, code);
        redis.opsForHash().putAll(otpKey, Map.of(
                FIELD_CODE, codeHash,
                FIELD_FAILS, "0"));
        redis.expire(otpKey, CODE_TTL);

        // 재전송은 새 요청이므로 requestKey를 매번 새로 만든다
        SmsSendResult result;
        try {
            result = smsService.send(SmsSendRequest.of(
                    phone,
                    purpose.messageType,
                    purpose.messageFormat.formatted(code),
                    purpose.messageType.name() + ":" + UUID.randomUUID()));
        } catch (RuntimeException e) {
            // 문자 이력 저장 등에서 예외가 나도, 가입 여부를 숨기는 용도에서는 가입되지 않은 번호와 같은 응답을 준다
            // 다른 용도는 기존처럼 예외를 그대로 던진다
            // sms 발송 중 예외 발생 시 실패한 otp가 redis에 남을 수 있음 -> 삭제 먼저
            deleteIfSameCode(otpKey, codeHash);
            if (!purpose.hideRegistration) {
                throw e;
            }
            log.warn("인증번호 문자 발송 중 오류가 발생했습니다. type={}", purpose.messageType, e);
            return response;
        }

        if (!result.success()) {
            deleteIfSameCode(otpKey, codeHash);

            // 가입 여부를 숨기는 용도에서는 가입되지 않은 번호와 똑같이 보이도록 성공 응답을 주고, 잠금과 횟수도 그대로 둔다
            if (purpose.hideRegistration) {
                log.warn("인증번호 문자 발송에 실패했습니다. type={}", purpose.messageType);
                return response;
            }

            // 발송에 실패하면 잠금을 지우고, 확보한 횟수를 돌려놓는다
            redis.delete(resendKey);
            redis.opsForValue().decrement(dailyKey);
            throw new BusinessException(AuthErrorCode.SMS_SEND_FAILED);
        }

        return response;
    }

    private void verifyCode(Purpose purpose, String phone, String code) {
        // keys 생성
        OtpKeys keys = createPhoneOtpKeys(purpose, phone);

        verifyCode(purpose, phone, code, keys);
    }

    // 존재 확인, 횟수 확인, 비교, 삭제를 Redis에서 한 번에 처리한다 (동시 요청이 중간에 끼어들 수 없다)
    private void verifyCode(Purpose purpose, String phone, String code, OtpKeys keys) {
        Long result = redis.execute(
                VERIFY_SCRIPT,
                List.of(keys.otpKey()),
                hashCode(phone, code),
                String.valueOf(MAX_FAILS));

        if (result != null && result == RESULT_SUCCESS) {
            return;
        }
        if (purpose.hideRegistration) {
            throw new BusinessException(AuthErrorCode.RESET_CODE_INVALID);
        }
        if (result == null || result == RESULT_EXPIRED) {
            throw new BusinessException(AuthErrorCode.CODE_EXPIRED);
        }
        if (result == RESULT_MISMATCH) {
            throw new BusinessException(AuthErrorCode.CODE_MISMATCH);
        }
        if (result == RESULT_EXCEEDED) {
            throw new BusinessException(AuthErrorCode.CODE_ATTEMPTS_EXCEEDED);
        }
    }

    private void deleteIfSameCode(String otpKey, String codeHash) {
        redis.execute(DELETE_IF_SAME_CODE_SCRIPT, List.of(otpKey), codeHash);
    }

    // 6자리 숫자는 해시만으로는 약해서 전화번호를 섞어 저장하고, 실패 횟수 제한으로 보완한다
    private String hashCode(String phone, String code) {
        return CryptoUtil.sha256Hex(phone + ":" + code);
    }

    private long incrementWithExpire(String key, Duration ttl) {
        Long count = redis.execute(INCREMENT_WITH_TTL_SCRIPT, List.of(key), String.valueOf(ttl.toMillis()));
        return count == null ? 0 : count;
    }

    // 로그인 유저 확인 메서드
    private void requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    
        userRepository.findById(userId)
            .filter(user -> user.getDeletedAt() == null)
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.UNAUTHORIZED)
            );
    }

    // 비상연락처 등록/수정 전에 전화번호 인증
    // 발송
    public ContactVerificationSendResponse sendContactCode(
        Long userId,
        ContactVerificationSendRequest request,
        String clientIp
    ) {
        requireActiveUser(userId);
        checkContactUserLimit(userId);
        checkIpLimit(clientIp);

        String phone = request.phoneNumber();

        OtpKeys keys = new OtpKeys(
            RedisKey.contactOtp(userId, phone),
            RedisKey.contactResend(userId, phone)
        );

        PhoneVerificationSendResponse result;

        try {
            result = sendCode(phone, Purpose.CONTACT, true, keys);
        } catch (BusinessException exception) {
            throw toContactException(exception);
        }

        return new ContactVerificationSendResponse(
            result.expiresInSeconds(),
            result.resendAvailableInSeconds()
        );
    }

    // 비상연락처 인증번호 확인 후 등록, 수정에 사용할 토큰 발급
    public ContactVerificationTokenResponse confirmContactCode(
        Long userId,
        ContactVerificationConfirmRequest request
    ) {
        requireActiveUser(userId);
    
        String phone = request.phoneNumber();
    
        OtpKeys keys = new OtpKeys(
            RedisKey.contactOtp(userId, phone),
            RedisKey.contactResend(userId, phone)
        );
    
        // 성공하면 인증번호 삭제
        try {
            verifyCode(Purpose.CONTACT, phone, request.code(), keys);
        } catch (BusinessException exception) {
            throw toContactException(exception);
        }
    
        String token = CryptoUtil.randomToken();
        String tokenHash = CryptoUtil.sha256Hex(token);
    
        // 토큰을 인증한 유저와 전화번호에 연결
        // 이후 등록/수정 시 이 값을 비교
        String verifiedValue = userId + ":" + phone;
    
        redis.opsForValue().set(
            RedisKey.contactVerified(tokenHash),
            verifiedValue,
            CONTACT_VERIFIED_TOKEN_TTL
        );
    
        return new ContactVerificationTokenResponse(
            token,
            (int) CONTACT_VERIFIED_TOKEN_TTL.toSeconds()
        );
    }
    
    // 연락처용 오류 변환
    private BusinessException toContactException(BusinessException exception) {
        if (exception.getErrorCode() == AuthErrorCode.CODE_EXPIRED) {
            return new BusinessException(ContactException.CONTACT_CODE_EXPIRED);
        }
        if (exception.getErrorCode() == AuthErrorCode.CODE_MISMATCH) {
            return new BusinessException(ContactException.CONTACT_CODE_MISMATCH);
        }
        if (exception.getErrorCode() == AuthErrorCode.CODE_ATTEMPTS_EXCEEDED) {
            return new BusinessException(
                ContactException.CONTACT_CODE_ATTEMPTS_EXCEEDED
            );
        }
        if (exception.getErrorCode() == AuthErrorCode.SMS_RESEND_TOO_SOON) {
            return new BusinessException(ContactException.CONTACT_SMS_RESEND_TOO_SOON);
        }
        if (exception.getErrorCode() == AuthErrorCode.SMS_SEND_FAILED) {
            return new BusinessException(ContactException.CONTACT_SMS_SEND_FAILED);
        }
    
        // 공통 발송 한도 초과 등은 원래 오류를 유지
        return exception;
    }


}

