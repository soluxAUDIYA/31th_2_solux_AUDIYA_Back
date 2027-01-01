package com.solux31th.audiya.domain.auth.redis;

public final class RedisKey {

    private RedisKey() {
    }

    // 가입 인증번호 (해시, 실패 횟수)
    public static String signupOtp(String phone) {
        return "otp:signup:" + phone;
    }

    // 가입 인증번호 재전송 잠금
    public static String signupResend(String phone) {
        return "otp:signup:resend:" + phone;
    }

    // 가입 인증 완료 토큰 (값: 인증된 전화번호)
    public static String signupVerified(String tokenHash) {
        return "signup:verified:" + tokenHash;
    }

    // 비밀번호 재설정 인증번호 (해시, 실패 횟수)
    public static String resetOtp(String phone) {
        return "otp:reset:" + phone;
    }

    // 비밀번호 재설정 인증번호 재전송 잠금
    public static String resetResend(String phone) {
        return "otp:reset:resend:" + phone;
    }

    // 비밀번호 재설정 토큰 (값: userId). 한 번 쓰면 삭제된다
    public static String resetToken(String tokenHash) {
        return "reset:token:" + tokenHash;
    }

    // 번호별 일일 SMS 발송 횟수
    public static String smsDaily(String phone) {
        return "sms:daily:" + phone;
    }

    // IP별 인증번호 요청 횟수
    public static String smsIp(String ip) {
        return "sms:ip:" + ip;
    }

    // refresh 토큰 (해시, 로그인 유지 여부). 기기별로 하나
    public static String refresh(Long userId, String deviceId) {
        return "refresh:" + userId + ":" + deviceId;
    }

    // 한 사용자의 모든 기기 refresh 토큰을 찾는 패턴 (SCAN용)
    public static String refreshPattern(Long userId) {
        return "refresh:" + userId + ":*";
    }

    // 로그인 실패 횟수 (전화번호별)
    public static String loginFail(String phone) {
        return "login:fail:" + phone;
    }

    // Contact 도메인 RedisKey
    // Contact 인증번호와 실패 횟수 저장
    public static String contactOtp(Long userId, String phone) {
        return "otp:contact:" + userId + ":" + phone;
    }

    // Contact 인증번호 재발송 대기
    public static String contactResend(Long userId, String phone) {
        return "otp:contact:resend:" + userId + ":" + phone;
    }

    // Contact 인증 완료 토큰 (값: userId, phone 연결)
    public static String contactVerified(String tokenHash) {
        return "contact:verified:" + tokenHash;
    }

    // 사용자별 Contact 인증번호 발송 요청 횟수
    public static String contactSmsUser(Long userId) {
        return "sms:contact:user:" + userId;
    }
}