package com.solux31th.audiya.domain.contact.dto.response;

public record ContactVerificationTokenResponse(
  String verificationToken,
  int expiresInSeconds
) {}
