package com.ecomm.userservice.user.service.impl;

import com.ecomm.userservice.common.response.ApiResponse;
import com.ecomm.userservice.support.TestSecurity;
import com.ecomm.userservice.user.dto.request.CreateUserProfileRequest;
import com.ecomm.userservice.user.dto.request.UpdateUserProfileRequest;
import com.ecomm.userservice.user.dto.response.UserProfileResponse;
import com.ecomm.userservice.user.entity.UserProfile;
import com.ecomm.userservice.user.exception.UserProfileNotFoundException;
import com.ecomm.userservice.user.repository.UserProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private UserProfileRepository userProfileRepository;

    @InjectMocks
    private UserProfileServiceImpl userProfileService;

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    @Test
    void createProfile_shouldSaveNewProfile_whenProfileDoesNotExist() {
        // given
        when(userProfileRepository.existsById(USER_ID)).thenReturn(false);

        // when
        ApiResponse<UserProfileResponse> response =
                userProfileService.createProfile(new CreateUserProfileRequest(USER_ID, "Orxan", "Qafarov"));

        // then
        assertThat(response.message()).isEqualTo("Profil yaradıldı.");
        verify(userProfileRepository).save(argThat((UserProfile profile) ->
                profile.getUserId().equals(USER_ID) && profile.getFirstName().equals("Orxan")));
    }

    @Test
    void createProfile_shouldReturnExistingProfile_whenCalledTwice() {
        // given
        UserProfile existing = UserProfile.builder().userId(USER_ID).firstName("Orxan").lastName("Qafarov").build();
        when(userProfileRepository.existsById(USER_ID)).thenReturn(true);
        when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.of(existing));

        // when
        ApiResponse<UserProfileResponse> response =
                userProfileService.createProfile(new CreateUserProfileRequest(USER_ID, "Başqa", "Ad"));

        // then
        assertThat(response.message()).isEqualTo("Profil artıq mövcuddur.");
        assertThat(response.data().firstName()).isEqualTo("Orxan");
        verify(userProfileRepository, never()).save(any());
    }

    @Test
    void updateMe_shouldKeepOldValue_whenNewValueIsBlank() {
        // given
        TestSecurity.loginAs(USER_ID);
        UserProfile profile = UserProfile.builder().userId(USER_ID).firstName("Orxan").lastName("Qafarov").build();
        when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.of(profile));

        // when
        userProfileService.updateMe(new UpdateUserProfileRequest(" ", "Yeni"));

        // then
        assertThat(profile.getFirstName()).isEqualTo("Orxan");
        assertThat(profile.getLastName()).isEqualTo("Yeni");
    }

    @Test
    void getUserById_shouldThrowNotFound_whenProfileDoesNotExist() {
        // given
        when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.empty());

        // when + then
        assertThatThrownBy(() -> userProfileService.getUserById(USER_ID))
                .isInstanceOf(UserProfileNotFoundException.class);
    }
}
