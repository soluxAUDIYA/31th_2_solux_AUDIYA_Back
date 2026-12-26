package com.solux31th.audiya.domain.aicall.entity;

// AI 통화 세션 상태. 끊긴 통화도 ENDED이고, 사유는 AiCallEndReason으로 구분한다
public enum AiCallStatus {
    CONNECTED,
    ENDED,
    FAILED
}
