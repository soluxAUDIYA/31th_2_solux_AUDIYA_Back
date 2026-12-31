package com.solux31th.audiya.domain.contact.dto.response;

public record SosRecipient(
  Long contactId,
  String phoneNumber,
  Integer priority
) {}
