package com.solux31th.audiya.domain.contact.dto.response;

public record ContactVerificationSendResponse(
  int expiresInSeconds,
  int resendAvailableInSeconds
) {}