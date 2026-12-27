package com.solux31th.audiya.domain.aicall.port;

// 통화 중 위험 감지에 쓰는 사용자의 안전 설정. 민감도는 0~100
public record SafetySnapshot(String sosMessage, String safeMessage, int screamSensitivity, int anomalySensitivity) {
}
