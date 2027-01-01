package com.solux31th.audiya.global.sms;

// 실제 문자 발송을 담당하는 인터페이스.
// app.sms.provider 값에 따라 LocalSmsSender(local) 또는 SolapiSmsSender(solapi) 하나만 등록된다.
// 도메인에서는 직접 쓰지 않고 SmsService를 통해서만 사용한다.
public interface SmsSender {

    // sms_log.provider에 기록되는 업체 이름
    String providerName();

    SmsSendResult send(String to, String content);
}