package com.ecomm.authservice.auth.service.impl;


import com.ecomm.authservice.auth.dto.request.SignupRequest;
import com.ecomm.authservice.auth.entity.TokenType;
import com.ecomm.authservice.auth.entity.User;
import com.ecomm.authservice.auth.entity.VerificationToken;
import com.ecomm.authservice.auth.exception.InvalidVerificationCodeException;
import com.ecomm.authservice.auth.repository.RoleRepository;
import com.ecomm.authservice.auth.repository.UserRepository;
import com.ecomm.authservice.auth.repository.VerificationTokenRepository;
import com.ecomm.authservice.auth.service.AuthService;
import com.ecomm.authservice.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public class AuthServiceImplIT {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private VerificationTokenRepository verificationTokenRepository;

    private String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.com";
    }

    private SignupRequest signupRequest(String email) {
        return new SignupRequest("Orxan", "Qafarov", email, "Password123", "Password123");
    }

    private VerificationToken findRegisterToken(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        return verificationTokenRepository.findByUserAndType(user, TokenType.REGISTER).orElseThrow();
    }

    @Test
    void adminSeeder_shouldCreateAllRoles_whenApplicationStarts() {
        assertThat(roleRepository.count()).isEqualTo(3);
        assertThat(userRepository.existsByEmail("admin@ecomm.com")).isTrue();
    }

    @Test
    void registerAndVerify_shouldActivateUser_whenCodeIsCorrect() {
        // given
        String email = uniqueEmail();
        authService.registerUser(signupRequest(email));
        assertThat(userRepository.findByEmail(email).orElseThrow().isEnabled()).isFalse();
        String code = findRegisterToken(email).getCode();

        // when
        authService.verifyCode(email, code);

        // then
        User activatedUser = userRepository.findByEmail(email).orElseThrow();
        assertThat(activatedUser.isEnabled()).isTrue();
        assertThat(verificationTokenRepository.findByUserAndType(activatedUser, TokenType.REGISTER)).isEmpty();
    }

    @Test
    void verifyCode_shouldPersistAttempts_whenCodeIsWrong() {
        // given
        String email = uniqueEmail();
        authService.registerUser(signupRequest(email));

        // when
        assertThatThrownBy(() -> authService.verifyCode(email, "abcdef"))
                .isInstanceOf(InvalidVerificationCodeException.class);

        // then
        assertThat(findRegisterToken(email).getAttempts()).isEqualTo(1);
    }
}
