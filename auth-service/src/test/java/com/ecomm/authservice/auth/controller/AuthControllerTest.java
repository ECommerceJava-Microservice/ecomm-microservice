package com.ecomm.authservice.auth.controller;

import com.ecomm.authservice.auth.exception.EmailAlreadyExistsException;
import com.ecomm.authservice.auth.exception.InvalidCredentialsException;
import com.ecomm.authservice.auth.service.AuthService;
import com.ecomm.authservice.common.response.ApiResponse;
import com.ecomm.authservice.security.JwtUtils;
import com.ecomm.authservice.security.UserDetailsServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@ActiveProfiles("test")
class AuthControllerTest {

    private static final String SIGNUP_URL = "/api/v1/auth/signup";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @MockitoBean
    private UserDetailsServiceImpl userDetailsService;

    private String signupJson(String email, String password, String confirmPassword) {
        return """
                {
                  "firstName": "Orxan",
                  "lastName": "Qafarov",
                  "email": "%s",
                  "password": "%s",
                  "confirmPassword": "%s"
                }
                """.formatted(email, password, confirmPassword);
    }

    @Test
    void signup_shouldReturn200_whenRequestIsValid() throws Exception {
        // given
        when(authService.registerUser(any()))
                .thenReturn(ApiResponse.success(null, "Qeydiyyat uğurludur! Kodu emailinizdən yoxlayın."));

        // when + then
        mockMvc.perform(post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("orxan@example.com", "Password123", "Password123")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Qeydiyyat uğurludur! Kodu emailinizdən yoxlayın."));
    }

    @Test
    void signup_shouldReturn400WithTranslatedMessage_whenEmailIsInvalid() throws Exception {
        mockMvc.perform(post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("bu-email-deyil", "Password123", "Password123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation xətası"))
                .andExpect(jsonPath("$.errors.email").value("Email formatı düzgün deyil"));

        verifyNoInteractions(authService);
    }

    @Test
    void signup_shouldReturn400_whenPasswordIsTooShort() throws Exception {
        mockMvc.perform(post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("orxan@example.com", "short", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value("Şifrə ən azı 8 simvol olmalıdır"));

        verifyNoInteractions(authService);
    }

    @Test
    void signup_shouldShowReason_whenPasswordsDiffer() throws Exception {
        mockMvc.perform(post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("orxan@example.com", "Password123", "Different123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.confirmPassword").value("Şifrələr bir-biri ilə eyni deyil!"));

        verifyNoInteractions(authService);
    }

    @Test
    void signup_shouldReturn409_whenEmailAlreadyExists() throws Exception {
        // given
        when(authService.registerUser(any())).thenThrow(new EmailAlreadyExistsException());

        // when + then
        mockMvc.perform(post(SIGNUP_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson("orxan@example.com", "Password123", "Password123")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Bu email artıq sistemdə var!"));
    }

    @Test
    void login_shouldReturn401_whenCredentialsAreInvalid() throws Exception {
        // given
        when(authService.login(any(), any())).thenThrow(new InvalidCredentialsException());

        // when + then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"orxan@example.com\", \"password\": \"Wrong123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email və ya parol yanlışdır"));
    }

    @Test
    void verifyLoginOtp_shouldReturn400_whenCodeParameterIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login/verify").param("email", "orxan@example.com"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.code").exists());

        verifyNoInteractions(authService);
    }
}