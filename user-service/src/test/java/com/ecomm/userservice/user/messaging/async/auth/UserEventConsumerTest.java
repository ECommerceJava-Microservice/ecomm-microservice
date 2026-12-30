package com.ecomm.userservice.user.messaging.async.auth;

import com.ecomm.userservice.user.dto.request.CreateUserProfileRequest;
import com.ecomm.userservice.user.service.UserProfileService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserEventConsumerTest {

    @Mock
    private UserProfileService userProfileService;

    @InjectMocks
    private UserEventConsumer userEventConsumer;

    @Test
    void onUserRegistered_shouldCreateProfileFromEvent() {
        // given
        UUID userId = UUID.randomUUID();

        // when
        userEventConsumer.onUserRegistered(new UserRegisteredEvent(UUID.randomUUID(), userId, "Orxan", "Qafarov"));

        // then
        verify(userProfileService).createProfile(new CreateUserProfileRequest(userId, "Orxan", "Qafarov"));
    }
}
