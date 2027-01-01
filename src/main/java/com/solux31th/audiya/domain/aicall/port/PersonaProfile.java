package com.solux31th.audiya.domain.aicall.port;

// AI 서버가 통화를 시작할 때 쓰는 페르소나 설정. prompt와 voice는 없으면 null
public record PersonaProfile(Long aiPersonaId, String name, String introLine, String voice) {
}
