package com.ecomm.authservice.auth.service.impl;

import com.ecomm.authservice.auth.dto.request.LoginRequest;
import com.ecomm.authservice.auth.dto.request.SignupRequest;
import com.ecomm.authservice.auth.dto.response.AuthResponse;
import com.ecomm.authservice.auth.entity.*;
import com.ecomm.authservice.auth.exception.*;
import com.ecomm.authservice.auth.messaging.async.notification.NotificationPort;
import com.ecomm.authservice.auth.messaging.async.user.UserRegisteredEventPort;
import com.ecomm.authservice.auth.repository.RefreshTokenRepository;
import com.ecomm.authservice.auth.repository.RoleRepository;
import com.ecomm.authservice.auth.repository.UserRepository;
import com.ecomm.authservice.auth.repository.VerificationTokenRepository;
import com.ecomm.authservice.common.response.ApiResponse;
import com.ecomm.authservice.security.JwtUtils;
import com.ecomm.authservice.security.UserDetailsImpl;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final String EMAIL = "orxan@example.com";
    private static final String PASSWORD = "Password123";
    private static final String ENCODED_PASSWORD = "encoded-password";
    private static final String CODE = "123456";

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder encoder;
    @Mock
    private NotificationPort notificationPort;
    @Mock
    private UserRegisteredEventPort userRegisteredEventPort;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtUtils jwtUtils;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private VerificationTokenRepository verificationTokenRepository;

    @Mock
    private HttpServletRequest httpRequest;

    @Mock
    private HttpServletResponse httpResponse;

    @InjectMocks
    private AuthServiceImpl authService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Role createUserRole() {
        return Role.builder()
                .roleId(1)
                .roleName(AppRole.ROLE_USER)
                .build();
    }

    private User createUser(boolean enabled) {
        return User.builder()
                .userId(UUID.randomUUID())
                .email(EMAIL)
                .password(ENCODED_PASSWORD)
                .enabled(enabled)
                .roles(Set.of(createUserRole()))
                .build();
    }

    private VerificationToken createToken(User user, TokenType type, LocalDateTime expiryDate) {
        return VerificationToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .code(CODE)
                .type(type)
                .expiryDate(expiryDate)
                .build();
    }

    private SignupRequest createSignupRequest (String confirmPassword) {
        return new SignupRequest("Orxan", "Qafarov", EMAIL, PASSWORD, confirmPassword);
    }

    @Nested
    class RegisterUser {

        @Test
        void registerUser_shouldThrowPasswordsDoNotMatch_whenPasswordsDiffer() {
            // given
            SignupRequest request = createSignupRequest("Different123");

            // when + then
            assertThatThrownBy(() -> authService.registerUser(request))
                    .isInstanceOf(PasswordsDoNotMatchException.class);

            verifyNoInteractions(userRepository);
        }

        @Test
        void registerUser_shouldThrowEmailAlreadyExists_whenEmailIsTaken() {
            // given
            SignupRequest request = createSignupRequest(PASSWORD);
            when(userRepository.existsByEmail(EMAIL)).thenReturn(true);

            // when + then
            assertThatThrownBy(() -> authService.registerUser(request))
                    .isInstanceOf(EmailAlreadyExistsException.class);
            verify(userRepository, never()).save(any());
            verifyNoInteractions(notificationPort, userRegisteredEventPort);
        }

        @Test
        void registerUser_shouldThrowRoleNotFound_whenUserRoleIsMissing() {
            // given
            SignupRequest request = createSignupRequest(PASSWORD);
            when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
            when(encoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
            when(roleRepository.findByRoleName(AppRole.ROLE_USER)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.registerUser(request))
                    .isInstanceOf(RoleNotFoundException.class);

            verify(userRepository, never()).save(any());
        }

        @Test
        void registerUser_shouldSaveDisabledUserAndSendCode_whenRequestIsValid() {
            // given
            SignupRequest request = createSignupRequest(PASSWORD);
            Role role = createUserRole();
            when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
            when(encoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
            when(roleRepository.findByRoleName(AppRole.ROLE_USER)).thenReturn(Optional.of(role));

            // when
            ApiResponse<Void> response = authService.registerUser(request);

            //then
            assertThat(response).isNotNull();

            ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
            verify(userRepository).save(userCaptor.capture());
            User savedUser = userCaptor.getValue();
            assertThat(savedUser.getEmail()).isEqualTo(EMAIL);
            assertThat(savedUser.getPassword()).isEqualTo(ENCODED_PASSWORD);
            assertThat(savedUser.isEnabled()).isFalse();
            assertThat(savedUser.getRoles()).containsExactly(role);

            ArgumentCaptor<VerificationToken> tokenCaptor = ArgumentCaptor.forClass(VerificationToken.class);
            verify(verificationTokenRepository).save(tokenCaptor.capture());
            VerificationToken savedToken = tokenCaptor.getValue();
            assertThat(savedToken.getType()).isEqualTo(TokenType.REGISTER);
            assertThat(savedToken.getCode()).matches("\\d{6}");
            assertThat(savedToken.getExpiryDate()).isAfter(LocalDateTime.now());

            verify(notificationPort).sendVerificationEmail(EMAIL, savedToken.getCode());
            verify(userRegisteredEventPort).publish(any(), eq(EMAIL), eq("Orxan"), eq("Qafarov"));
        }

        @Test
        void registerUser_shouldThrowEmailSendFailed_whenNotificationFails() {
            //given
            SignupRequest request = createSignupRequest(PASSWORD);
            when(userRepository.existsByEmail(EMAIL)).thenReturn(false);
            when(encoder.encode(PASSWORD)).thenReturn(ENCODED_PASSWORD);
            when(roleRepository.findByRoleName(AppRole.ROLE_USER)).thenReturn(Optional.of(createUserRole()));
            doThrow(new RuntimeException("Kafka Əlçatmazdır"))
                    .when(notificationPort).sendVerificationEmail(eq(EMAIL), anyString());

            // when + then
            assertThatThrownBy(() -> authService.registerUser(request))
                    .isInstanceOf(EmailSendFailedException.class);

            verifyNoInteractions(userRegisteredEventPort);
        }
    }

    @Nested
    class VerifyCode{
        @Test
        void verifyCode_shouldThrowUserNotFound_whenEmailIsUnknown() {
            // given
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, CODE))
                    .isInstanceOf(UserNotFoundException.class);

            verifyNoInteractions(verificationTokenRepository);
        }

        @Test
        void verifyCode_shouldThrowCodeNotFound_whenTokenDoesNotExist() {
            // given
            User user = createUser(false);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, CODE)).isInstanceOf(VerificationCodeNotFoundException.class);
        }

        @Test
        void verifyCode_shouldDeleteTokenAndThrowExpired_whenCodeIsExpired() {
            //given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER, LocalDateTime.now().minusMinutes(1));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            // when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, CODE))
                    .isInstanceOf(VerificationCodeExpiredException.class);

            verify(verificationTokenRepository).delete(token);
            assertThat(user.isEnabled()).isFalse();
        }

        @Test
        void verifyCode_shouldIncreaseAttempts_whenCodeIsWrong() {
            // given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER, LocalDateTime.now().plusMinutes(10));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            // when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, "000000"))
                    .isInstanceOf(InvalidVerificationCodeException.class);

            assertThat(token.getAttempts()).isEqualTo(1);
            assertThat(token.getBlockedUntil()).isNull();
            verify(verificationTokenRepository).save(token);
        }

        @Test
        void verifyCode_shouldBlockToken_whenThirdAttemptIsWrong() {
            // given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER, LocalDateTime.now().plusMinutes(10));
            token.setAttempts(2);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            // when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, "000000"))
                    .isInstanceOf(InvalidVerificationCodeException.class);

            assertThat(token.getAttempts()).isEqualTo(3);
            assertThat(token.getBlockedUntil()).isAfter(LocalDateTime.now());
            verify(verificationTokenRepository).save(token);
        }

        @Test
        void verifyCode_shouldThrowTooManyAttempts_whenTokenIsBlocked() {
            // given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER,LocalDateTime.now().plusMinutes(10));
            token.setBlockedUntil(LocalDateTime.now().plusMinutes(10));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            //when + then
            assertThatThrownBy(() -> authService.verifyCode(EMAIL, CODE))
                    .isInstanceOf(TooManyAttemptsException.class);

            verify(verificationTokenRepository, never()).save(any());
            assertThat(user.isEnabled()).isFalse();
        }

        @Test
        void verifyCode_shouldEnableUserAndDeleteToken_whenCodeIsCorrect() {
            // given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER, LocalDateTime.now().plusMinutes(10));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            // when
            authService.verifyCode(EMAIL, CODE);

            // then
            assertThat(user.isEnabled()).isTrue();
            verify(userRepository).save(user);
            verify(verificationTokenRepository).delete(token);
        }
    }

    @Nested
    class ResendVerificationCode {
        @Test
        void resendVerificationCode_shouldThrowUserNotFound_whenEmailIsUnknown() {
            // given
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.resendVerificationCode(EMAIL))
                    .isInstanceOf(UserNotFoundException.class);
        }

        @Test
        void resendVerificationCode_shouldThrowAlreadyActive_whenUserIsEnabled() {
            // given
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(createUser(true)));

            //when + given
            assertThatThrownBy(() -> authService.resendVerificationCode(EMAIL))
                    .isInstanceOf(AccountAlreadyActiveException.class);

            verifyNoInteractions(verificationTokenRepository, notificationPort);
        }

        @Test
        void resendVerificationCode_shouldThrowAlreadySent_whenCurrentCodeIsStillValid() {
            // given
            User user = createUser(false);
            VerificationToken token = createToken(user, TokenType.REGISTER, LocalDateTime.now().plusMinutes(10));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(token));

            // when + then
            assertThatThrownBy(() -> authService.resendVerificationCode(EMAIL))
                    .isInstanceOf(VerificationCodeAlreadySentException.class);

            verify(verificationTokenRepository, never()).save(any());
            verifyNoInteractions(notificationPort);
        }

        @Test
        void resendVerificationCode_shouldReplaceExpiredCode_whenOldCodeIsExpired() {
            //given
            User user = createUser(false);
            VerificationToken oldToken = createToken(user, TokenType.REGISTER, LocalDateTime.now().minusMinutes(1));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER)).thenReturn(Optional.of(oldToken));

            // when
            authService.resendVerificationCode(EMAIL);

            // then
            verify(verificationTokenRepository).delete(oldToken);

            ArgumentCaptor<VerificationToken> tokenCaptor = ArgumentCaptor.forClass(VerificationToken.class);
            verify(verificationTokenRepository).save(tokenCaptor.capture());
            VerificationToken newToken = tokenCaptor.getValue();
            assertThat(newToken.getType()).isEqualTo(TokenType.REGISTER);
            assertThat(newToken.getExpiryDate()).isAfter(LocalDateTime.now());

            verify(notificationPort).sendVerificationEmail(EMAIL, newToken.getCode());
        }
    }

    @Nested
    class Login {
        @Test
        void login_shouldThrowInvalidCredentials_whenPasswordIsWrong() {
            // given
            when(authenticationManager.authenticate(any()))
                    .thenThrow(new BadCredentialsException("Bad Credentials(yanlış giriş məlumatları)"));
            // when + then
            assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, "WrongPassword"), httpResponse))
                    .isInstanceOf(InvalidCredentialsException.class);

            verifyNoInteractions(verificationTokenRepository, notificationPort);
        }

        @Test
        void login_shouldThrowAccountNotActive_whenUserIsDisabled() {
            // given
            when(authenticationManager.authenticate(any()))
                    .thenThrow(new DisabledException("User is Disabled"));

            // then + given
            assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, PASSWORD), httpResponse))
                    .isInstanceOf(AccountNotActiveException.class);

            verifyNoInteractions(verificationTokenRepository, notificationPort);
        }

        @Test
        void login_shouldThrowAlreadySent_whenValidOtpExists() {
            // given
            User user = createUser(true);
            mockSuccessfulAuthentication();
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA))
                    .thenReturn(Optional.of(createToken(user, TokenType.LOGIN_2FA, LocalDateTime.now().plusMinutes(3))));

            // when + then
            assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, PASSWORD), httpResponse))
                    .isInstanceOf(VerificationCodeAlreadySentException.class);

            verifyNoInteractions(notificationPort);
        }

        @Test
        void login_shouldSaveOtpAndSendEmail_whenCredentialsAreValid() {
            // given
            User user = createUser(true);
            Authentication authentication = mockSuccessfulAuthentication();
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA)).thenReturn(Optional.empty());

            // when
            authService.login(new LoginRequest(EMAIL, PASSWORD), httpResponse);

            // then
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(authentication);

            ArgumentCaptor<VerificationToken> tokenCaptor = ArgumentCaptor.forClass(VerificationToken.class);
            verify(verificationTokenRepository).save(tokenCaptor.capture());
            VerificationToken otp = tokenCaptor.getValue();
            assertThat(otp.getType()).isEqualTo(TokenType.LOGIN_2FA);
            assertThat(otp.getCode()).matches("\\d{6}");

            verify(notificationPort).sendLoginOtpEmail(EMAIL, otp.getCode());
        }

        // köməkçi metod
        private Authentication mockSuccessfulAuthentication() {
            Authentication authentication = mock(Authentication.class);
            UserDetailsImpl userDetails = mock(UserDetailsImpl.class);
            when(userDetails.getEmail()).thenReturn(EMAIL);
            when(authentication.getPrincipal()).thenReturn(userDetails);
            when(authenticationManager.authenticate(any())).thenReturn(authentication);
            return authentication;
        }
    }

    @Nested
    class VerifyLoginOtp {
        @Test
        void verifyLoginOtp_shouldThrowCodeNotFound_whenOtpDoesNotExist() {
            // given
            User user = createUser(true);
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.verifyLoginOtp(EMAIL, CODE, httpResponse))
                    .isInstanceOf(VerificationCodeNotFoundException.class);

            verifyNoInteractions(jwtUtils, refreshTokenRepository);
        }

        @Test
        void verifyLoginOtp_shouldDeleteOtpAndThrowExpired_whenOtpIsExpired() {
            // given
            User user = createUser(true);
            VerificationToken otp = createToken(user, TokenType.LOGIN_2FA, LocalDateTime.now().minusMinutes(1));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA)).thenReturn(Optional.of(otp));

            // when + then
            assertThatThrownBy(() -> authService.verifyLoginOtp(EMAIL, CODE, httpResponse))
                    .isInstanceOf(VerificationCodeExpiredException.class);

            verify(verificationTokenRepository).delete(otp);
            verifyNoInteractions(jwtUtils);
        }

        @Test
        void verifyLoginOtp_shouldIncreaseAttempts_whenOtpIsWrong() {
            // given
            User user =  createUser(true);
            VerificationToken otp = createToken(user, TokenType.LOGIN_2FA, LocalDateTime.now().plusMinutes(3));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA)).thenReturn(Optional.of(otp));

            //when + then
            assertThatThrownBy(() -> authService.verifyLoginOtp(EMAIL, "000000", httpResponse))
                    .isInstanceOf(InvalidVerificationCodeException.class);

            assertThat(otp.getAttempts()).isEqualTo(1);
            verifyNoInteractions(jwtUtils, refreshTokenRepository);
        }

        @Test
        void verifyLoginOtp_shouldIssueTokens_whenOtpIsCorrect() {
            // given
            User user = createUser(true);
            VerificationToken otp = createToken(user, TokenType.LOGIN_2FA, LocalDateTime.now().plusMinutes(3));
            ResponseCookie accessCookie = ResponseCookie.from("accessToken", "access-jwt").build();
            ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", "refresh-jwt").build();

            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.LOGIN_2FA)).thenReturn(Optional.of(otp));
            when(jwtUtils.generateAccessCookie(user.getUserId(), EMAIL, List.of("ROLE_USER"))).thenReturn(accessCookie);
            when(jwtUtils.generateRefreshCookie(EMAIL)).thenReturn(refreshCookie);

            //when
            ApiResponse<AuthResponse> response = authService.verifyLoginOtp(EMAIL, CODE, httpResponse);

            //then
            assertThat(response).isNotNull();
            verify(verificationTokenRepository).delete(otp);
            verify(refreshTokenRepository).deleteByUser(user);


            ArgumentCaptor<RefreshToken> refreshCaptor = ArgumentCaptor.forClass(RefreshToken.class);
            verify(refreshTokenRepository).save(refreshCaptor.capture());
            RefreshToken savedRefresh = refreshCaptor.getValue();
            assertThat(savedRefresh.getToken()).isEqualTo("refresh-jwt");
            assertThat(savedRefresh.getUser()).isSameAs(user);
            assertThat(savedRefresh.getExpiryDate()).isAfter(Instant.now());

            verify(httpResponse).addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
            verify(httpResponse).addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
        }
    }

    @Nested
    class Logout {
        @Test
        void logout_shouldDeleteRefreshTokenAndClearCookies_whenCookieExists() {
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn("refresh-jwt");
            mockClearCookies();

            // when
            authService.logout(httpRequest, httpResponse);

            // then
            verify(refreshTokenRepository).deleteByToken("refresh-jwt");
            verify(httpResponse, times(2)).addHeader(eq(HttpHeaders.SET_COOKIE), anyString());
        }

        @Test
        void logout_shouldOnlyClearCookies_whenCookieIsMissing() {
            // given
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn(null);
            mockClearCookies();

            // when
            authService.logout(httpRequest, httpResponse);

            // then
            verifyNoInteractions(refreshTokenRepository);
            verify(httpResponse, times(2)).addHeader(eq(HttpHeaders.SET_COOKIE), anyString());
        }

        // köməkçi metod
        private void mockClearCookies() {
            when(jwtUtils.clearAccessCookie()).thenReturn(ResponseCookie.from("accessToken", "").maxAge(0).build());
            when(jwtUtils.clearRefreshCookie()).thenReturn(ResponseCookie.from("refreshToken", "").maxAge(0).build());
        }
    }

    @Nested
    class RefreshTokenFlow {
        @Test
        void refreshToken_shouldThrowInvalid_whenCookieIsMissing() {
            // given
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn(null);

            // when + then
            assertThatThrownBy(() -> authService.refreshToken(httpRequest, httpResponse))
                    .isInstanceOf(RefreshTokenInvalidException.class);

            verify(jwtUtils, never()).validateToken(any());
            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        void refreshToken_shouldThrowInvalid_whenSignatureIsInvalid() {
            // given
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn("tampered-jwt");
            when(jwtUtils.validateToken("tampered-jwt")).thenReturn(false);

            // when + then
            assertThatThrownBy(() -> authService.refreshToken(httpRequest, httpResponse))
                    .isInstanceOf(RefreshTokenInvalidException.class);

            verifyNoInteractions(refreshTokenRepository);
        }

        @Test
        void refreshToken_shouldThrowInvalid_whenTokenIsNotInDatabase() {
            // given
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn("refresh-token");
            when(jwtUtils.validateToken("refresh-token")).thenReturn(true);
            when(refreshTokenRepository.findByToken("refresh-token")).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.refreshToken(httpRequest, httpResponse))
                    .isInstanceOf(RefreshTokenInvalidException.class);
        }

        @Test
        void refreshToken_shouldDeleteAndThrowExpired_whenTokenIsExpired() {
            // given
            RefreshToken dbToken = RefreshToken.builder()
                    .token("refresh-jwt")
                    .user(createUser(true))
                    .expiryDate(Instant.now().minusSeconds(60))
                    .build();
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn("refresh-jwt");
            when(jwtUtils.validateToken("refresh-jwt")).thenReturn(true);
            when(refreshTokenRepository.findByToken("refresh-jwt")).thenReturn(Optional.of(dbToken));

            // when + then
            assertThatThrownBy(() -> authService.refreshToken(httpRequest, httpResponse))
                    .isInstanceOf(RefreshTokenExpiredException.class);

            verify(refreshTokenRepository).delete(dbToken);
        }

        @Test
        void refreshToken_shouldIssueNewAccessCookie_whenTokenIsValid() {
            // given
            User user = createUser(true);
            RefreshToken dbToken = RefreshToken.builder()
                    .token("refresh-jwt")
                    .user(user)
                    .expiryDate(Instant.now().plusSeconds(3600))
                    .build();

            ResponseCookie accessCookie = ResponseCookie.from("access-cookie", "new-access-jwt").build();
            when(jwtUtils.getRefreshTokenFromCookie(httpRequest)).thenReturn("refresh-jwt");
            when(jwtUtils.validateToken("refresh-jwt")).thenReturn(true);
            when(refreshTokenRepository.findByToken("refresh-jwt")).thenReturn(Optional.of(dbToken));
            when(jwtUtils.generateAccessCookie(user.getUserId(), EMAIL, List.of("ROLE_USER"))).thenReturn(accessCookie);

            // when
            ApiResponse<AuthResponse> response = authService.refreshToken(httpRequest, httpResponse);

            // then
            assertThat(response).isNotNull();
            verify(httpResponse).addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
            verify(refreshTokenRepository, never()).delete(any());
        }
    }

    @Nested
    class ForgotPassword {
        @Test
        void forgotPassword_shouldThrowUserNotFound_whenEmailIsUnknown() {
            // given
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.forgotPassword(EMAIL))
                    .isInstanceOf(UserNotFoundException.class);
        }

        @Test
        void forgotPassword_shouldThrowAccountNotActive_whenUserIsDisabled() {
            // given
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(createUser(false)));

            // when + then
            assertThatThrownBy(() -> authService.forgotPassword(EMAIL))
                    .isInstanceOf(AccountNotActiveException.class);

            verifyNoInteractions(verificationTokenRepository, notificationPort);
        }

        @Test
        void forgotPassword_shouldReplaceOldTokenAndSendLink_whenUserIsActive() {
            // given
            User user = createUser(true);
            VerificationToken oldToken = createToken(user, TokenType.RESET_PASSWORD, LocalDateTime.now().plusMinutes(10));
            when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
            when(verificationTokenRepository.findByUserAndType(user, TokenType.RESET_PASSWORD)).thenReturn(Optional.of(oldToken));

            // when
            authService.forgotPassword(EMAIL);

            // then
            verify(verificationTokenRepository).delete(oldToken);

            ArgumentCaptor<VerificationToken> tokenCaptor = ArgumentCaptor.forClass(VerificationToken.class);
            verify(verificationTokenRepository).save(tokenCaptor.capture());
            VerificationToken resetToken = tokenCaptor.getValue();
            assertThat(resetToken.getType()).isEqualTo(TokenType.RESET_PASSWORD);
            assertThatCode(() -> UUID.fromString(resetToken.getCode())).doesNotThrowAnyException();

            verify(notificationPort).sendPasswordResetEmail(EMAIL, resetToken.getCode());
        }
    }

    @Nested
    class ResetPassword {
        private static final String RESET_TOKEN = "reset_token";
        private static final String NEW_PASSWORD = "NewPassword123";

        @Test
        void resetPassword_shouldThrowPasswordsDoNotMatch_whenPasswordsDiffer() {
            // when + then
            assertThatThrownBy(() -> authService.resetPassword(RESET_TOKEN, NEW_PASSWORD, "Different123"))
                    .isInstanceOf(PasswordsDoNotMatchException.class);
            verifyNoInteractions(verificationTokenRepository, userRepository);
        }

        @Test
        void resetPassword_shouldThrowInvalid_whenTokenIsUnknown() {
            // given
            when(verificationTokenRepository.findByCodeAndType(RESET_TOKEN, TokenType.RESET_PASSWORD)).thenReturn(Optional.empty());

            // when + then
            assertThatThrownBy(() -> authService.resetPassword(RESET_TOKEN, NEW_PASSWORD, NEW_PASSWORD))
                    .isInstanceOf(ResetTokenInvalidException.class);
        }

        @Test
        void resetPassword_shouldDeleteAndThrowExpired_whenTokenIsExpired() {
            // given
            VerificationToken token = createToken(createUser(true), TokenType.RESET_PASSWORD, LocalDateTime.now().minusMinutes(1));
            when(verificationTokenRepository.findByCodeAndType(RESET_TOKEN, TokenType.RESET_PASSWORD)).thenReturn(Optional.of(token));

            // when + then
            assertThatThrownBy(() -> authService.resetPassword(RESET_TOKEN, NEW_PASSWORD, NEW_PASSWORD))
                    .isInstanceOf(ResetTokenExpiredException.class);

            verify(verificationTokenRepository).delete(token);
            verifyNoInteractions(userRepository);
        }

        @Test
        void resetPassword_shouldSaveEncodedPassword_whenTokenIsValid() {
            // given
            User user = createUser(true);
            VerificationToken token = createToken(user,TokenType.RESET_PASSWORD, LocalDateTime.now().plusMinutes(10));
            when(verificationTokenRepository.findByCodeAndType(RESET_TOKEN, TokenType.RESET_PASSWORD)).thenReturn(Optional.of(token));
            when(encoder.encode(NEW_PASSWORD)).thenReturn("new-encoded-password");

            // when
            authService.resetPassword(RESET_TOKEN, NEW_PASSWORD, NEW_PASSWORD);

            // then
            assertThat(user.getPassword()).isEqualTo("new-encoded-password");
            verify(userRepository).save(user);
            verify(verificationTokenRepository).delete(token);
        }
    }
}