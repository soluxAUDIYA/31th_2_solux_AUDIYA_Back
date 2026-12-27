package com.solux31th.audiya.domain.auth.controller;

import com.solux31th.audiya.domain.auth.dto.request.NicknameUpdateRequest;
import com.solux31th.audiya.domain.auth.service.UserService;
import com.solux31th.audiya.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.security.web.method.annotation.CurrentSecurityContextArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserControllerTest {

    private final UserService userService = mock(UserService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new UserController(userService))
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver(),
                    new CurrentSecurityContextArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    // 1글자, 13글자, 공백 포함, 허용하지 않는 특수문자
    @ParameterizedTest
    @ValueSource(strings = {"", "가", "가나다라마바사아자차카타파", "다 은", "daeun!"})
    void 형식에_맞지_않는_닉네임은_400이다(String nickname) throws Exception {
        expectInvalid("{\"nickname\":\"" + nickname + "\"}");
    }

    @Test
    void 닉네임이_없으면_400이다() throws Exception {
        expectInvalid("{}");
    }

    @Test
    void 토큰의_사용자와_비밀번호_버전을_서비스에_넘긴다() throws Exception {
        var authentication = new UsernamePasswordAuthenticationToken(1L, null, List.of());
        authentication.setDetails(3L);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        mockMvc.perform(patch("/users/me/nickname").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"새닉네임\"}"))
                .andExpect(status().isOk());

        verify(userService).changeNickname(1L, 3L, new NicknameUpdateRequest("새닉네임"));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void expectInvalid(String body) throws Exception {
        mockMvc.perform(patch("/users/me/nickname").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].reason").value("NICKNAME_INVALID"));
        verifyNoInteractions(userService);
    }
}
