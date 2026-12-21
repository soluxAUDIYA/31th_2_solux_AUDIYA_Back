package com.solux31th.audiya.domain.route.controller;

import com.solux31th.audiya.domain.route.dto.request.SearchHistoryCreateRequest;
import com.solux31th.audiya.domain.route.dto.response.SearchHistoryCreateResponse;
import com.solux31th.audiya.domain.route.dto.response.SearchHistoryListResponse;
import com.solux31th.audiya.domain.route.service.SearchHistoryService;
import com.solux31th.audiya.domain.trip.support.RequestUserResolver;
import com.solux31th.audiya.global.response.ApiResponse;
import com.solux31th.audiya.global.response.SuccessCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/search-histories")
@RequiredArgsConstructor
public class SearchHistoryController {

    private final SearchHistoryService searchHistoryService;
    private final RequestUserResolver userResolver;

    @GetMapping
    public ApiResponse<SearchHistoryListResponse> getHistories(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "INVALID_SIZE")
            @Max(value = 30, message = "INVALID_SIZE") int size) {
        return ApiResponse.ok(searchHistoryService.getHistories(userResolver.resolve(principalUserId, testUserId), size));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SearchHistoryCreateResponse>> saveHistory(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @Valid @RequestBody SearchHistoryCreateRequest request) {
        SearchHistoryCreateResponse data =
                searchHistoryService.saveHistory(userResolver.resolve(principalUserId, testUserId), request);
        return ResponseEntity
                .status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.of(SuccessCode.CREATED, data));
    }

    @DeleteMapping("/{searchHistoryId}")
    public ApiResponse<Void> deleteHistory(
            @AuthenticationPrincipal Long principalUserId,
            @RequestHeader(value = RequestUserResolver.TEST_USER_ID_HEADER, required = false) Long testUserId,
            @PathVariable Long searchHistoryId) {
        searchHistoryService.deleteHistory(userResolver.resolve(principalUserId, testUserId), searchHistoryId);
        return ApiResponse.ok();
    }
}
