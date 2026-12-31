package com.solux31th.audiya.domain.contact.controller;

import com.solux31th.audiya.domain.contact.dto.request.ContactCreateRequest;
import com.solux31th.audiya.domain.contact.dto.request.ContactUpdateRequest;
import com.solux31th.audiya.domain.contact.dto.response.ContactResponse;
import com.solux31th.audiya.domain.contact.dto.request.ContactSmsSettingUpdateRequest;
import com.solux31th.audiya.domain.contact.service.ContactService;
import com.solux31th.audiya.global.exception.BusinessException;
import com.solux31th.audiya.global.exception.CommonErrorCode;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.solux31th.audiya.domain.contact.dto.request.ContactPriorityUpdateRequest;
import com.solux31th.audiya.domain.auth.service.PhoneVerificationService;
import com.solux31th.audiya.domain.contact.dto.request.ContactVerificationSendRequest;
import com.solux31th.audiya.domain.contact.dto.request.ContactVerificationConfirmRequest;
import com.solux31th.audiya.domain.contact.dto.response.ContactVerificationSendResponse;
import com.solux31th.audiya.domain.contact.dto.response.ContactVerificationTokenResponse;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/contacts")
public class ContactController {

  private final ContactService contactService;
  private final PhoneVerificationService phoneVerificationService;

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ApiResponse<ContactResponse> createContact(
    @AuthenticationPrincipal Long userId,
    @Valid @RequestBody ContactCreateRequest request
  ) {
    if (userId == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }

    return ApiResponse.of(
      SuccessCode.CREATED,
      contactService.createContact(userId, request)
    );
  }

  @GetMapping
  public ApiResponse<List<ContactResponse>> getContacts(
    @AuthenticationPrincipal Long userId
  ) {
    requireUser(userId);

    return ApiResponse.ok(contactService.getContacts(userId));
  }

  @PutMapping("/{contactId}")
  public ApiResponse<ContactResponse> updateContact(
    @AuthenticationPrincipal Long userId,
    @PathVariable("contactId") Long contactId,
    @Valid @RequestBody ContactUpdateRequest request
  ) {
    requireUser(userId);

    return ApiResponse.ok(
      contactService.updateContact(userId, contactId, request)
    );
  }

  @DeleteMapping("/{contactId}")
  public ApiResponse<Void> deleteContact(
    @AuthenticationPrincipal Long userId,
    @PathVariable("contactId") Long contactId
  ) {
    requireUser(userId);

    contactService.deleteContact(userId, contactId);

    return ApiResponse.ok();
  }

  @PatchMapping("/{contactId}/sms-setting")
  public ApiResponse<ContactResponse> updateSmsSetting(
    @AuthenticationPrincipal Long userId,
    @PathVariable("contactId") Long contactId,
    @Valid @RequestBody ContactSmsSettingUpdateRequest request
  ) {
    requireUser(userId);

    return ApiResponse.ok(
      contactService.updateSmsSetting(userId, contactId, request)
    );
  }

  @PatchMapping("/{contactId}/priority")
  public ApiResponse<ContactResponse> updatePriority(
    @AuthenticationPrincipal Long userId,
    @PathVariable("contactId") Long contactId,
    @Valid @RequestBody ContactPriorityUpdateRequest request
  ) {
    requireUser(userId);
    return ApiResponse.ok(contactService.updatePriority(userId, contactId, request));
  }

  private void requireUser(Long userId) {
    if (userId == null) {
      throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
    }
  }

  // 인증번호
  @PostMapping("/phone-verifications")
  public ApiResponse<ContactVerificationSendResponse> sendVerificationCode(
    @AuthenticationPrincipal Long userId,
    @Valid @RequestBody ContactVerificationSendRequest request,
    HttpServletRequest httpRequest
  ) {
    requireUser(userId);
  
    ContactVerificationSendResponse response =
      phoneVerificationService.sendContactCode(
        userId,
        request,
        httpRequest.getRemoteAddr()
      );
  
    return new ApiResponse<>(
      true,
      "OK",
      "연락처 인증번호가 발송되었습니다.",
      response,
      null
    );
  }

  @PostMapping("/phone-verifications/confirm")
  public ApiResponse<ContactVerificationTokenResponse> confirmVerificationCode(
    @AuthenticationPrincipal Long userId,
    @Valid @RequestBody ContactVerificationConfirmRequest request
  ) {
    requireUser(userId);
  
    ContactVerificationTokenResponse response =
      phoneVerificationService.confirmContactCode(userId, request);
  
    return new ApiResponse<>(
      true,
      "OK",
      "연락처 전화번호 인증이 완료되었습니다.",
      response,
      null
    );
  }
}
