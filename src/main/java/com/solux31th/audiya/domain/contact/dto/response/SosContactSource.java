package com.solux31th.audiya.domain.contact.dto.response;

public record SosContactSource(
  Long contactId,
  String phoneNumber,
  Integer priority
) {}
