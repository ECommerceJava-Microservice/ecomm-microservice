package com.ecomm.userservice.address.service.impl;

import com.ecomm.userservice.address.dto.request.AddressRequest;
import com.ecomm.userservice.address.dto.response.AddressResponse;
import com.ecomm.userservice.address.entity.Address;
import com.ecomm.userservice.address.exception.AddressAccessDeniedException;
import com.ecomm.userservice.address.exception.AddressNotFoundException;
import com.ecomm.userservice.address.repository.AddressRepository;
import com.ecomm.userservice.common.response.ApiResponse;
import com.ecomm.userservice.support.TestSecurity;
import com.ecomm.userservice.user.entity.UserProfile;
import com.ecomm.userservice.user.exception.UserProfileNotFoundException;
import com.ecomm.userservice.user.repository.UserProfileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private AddressRepository addressRepository;
    @Mock
    private UserProfileRepository userProfileRepository;

    @InjectMocks
    private AddressServiceImpl addressService;

    private UserProfile profile;

    @BeforeEach
    void setUp() {
        TestSecurity.loginAs(USER_ID);
        profile = UserProfile.builder()
                .userId(USER_ID)
                .firstName("Orxan")
                .lastName("Qafarov")
                .build();
    }

    @AfterEach
    void logout() {
        TestSecurity.logout();
    }

    private AddressRequest request(boolean isDefault) {
        return new AddressRequest("Ev", "Azərbaycan", "Bakı", "Nizami küç. 1", "AZ1000", "+994501234567", isDefault);
    }

    private Address address(UserProfile owner, boolean isDefault) {
        return Address.builder()
                .addressId(UUID.randomUUID())
                .userProfile(owner)
                .title("İş")
                .city("Bakı")
                .street("Füzuli küç. 5")
                .phone("+994501234567")
                .isDefault(isDefault)
                .build();
    }

    private void mockCurrentProfile() {
        when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.of(profile));
    }

    @Test
    void addAddress_shouldThrowProfileNotFound_whenProfileDoesNotExist() {
        // given
        when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.empty());

        // when + then
        assertThatThrownBy(() -> addressService.addAddress(request(false)))
                .isInstanceOf(UserProfileNotFoundException.class);

        verify(addressRepository, never()).save(any());
    }

    @Test
    void addAddress_shouldUnsetPreviousDefault_whenNewAddressIsDefault() {
        // given
        Address oldDefault = address(profile, true);
        mockCurrentProfile();
        when(addressRepository.findByUserProfileAndIsDefaultTrue(profile)).thenReturn(Optional.of(oldDefault));
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        ApiResponse<AddressResponse> response = addressService.addAddress(request(true));

        // then
        assertThat(oldDefault.isDefault()).isFalse();
        assertThat(response.data().isDefault()).isTrue();
        verify(addressRepository).save(oldDefault);
    }

    @Test
    void addAddress_shouldNotTouchDefaults_whenNewAddressIsNotDefault() {
        // given
        mockCurrentProfile();
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        ApiResponse<AddressResponse> response = addressService.addAddress(request(false));

        // then
        assertThat(response.data().city()).isEqualTo("Bakı");
        verify(addressRepository, never()).findByUserProfileAndIsDefaultTrue(any());
    }

    @Test
    void updateAddress_shouldThrowAccessDenied_whenAddressBelongsToAnotherUser() {
        // given
        UserProfile otherProfile = UserProfile.builder().userId(UUID.randomUUID()).build();
        Address othersAddress = address(otherProfile, false);
        mockCurrentProfile();
        when(addressRepository.findById(othersAddress.getAddressId())).thenReturn(Optional.of(othersAddress));

        // when + then
        assertThatThrownBy(() -> addressService.updateAddress(othersAddress.getAddressId(), request(false)))
                .isInstanceOf(AddressAccessDeniedException.class);

        verify(addressRepository, never()).save(any());
    }

    @Test
    void deleteAddress_shouldThrowNotFound_whenAddressDoesNotExist() {
        // given
        UUID addressId = UUID.randomUUID();
        mockCurrentProfile();
        when(addressRepository.findById(addressId)).thenReturn(Optional.empty());

        // when + then
        assertThatThrownBy(() -> addressService.deleteAddress(addressId))
                .isInstanceOf(AddressNotFoundException.class);
    }

    @Test
    void setDefaultAddress_shouldMoveDefaultFlagToChosenAddress() {
        // given
        Address oldDefault = address(profile, true);
        Address chosen = address(profile, false);
        mockCurrentProfile();
        when(addressRepository.findById(chosen.getAddressId())).thenReturn(Optional.of(chosen));
        when(addressRepository.findByUserProfileAndIsDefaultTrue(profile)).thenReturn(Optional.of(oldDefault));
        when(addressRepository.save(any(Address.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        addressService.setDefaultAddress(chosen.getAddressId());

        // then
        assertThat(oldDefault.isDefault()).isFalse();
        assertThat(chosen.isDefault()).isTrue();
    }

    @Test
    void getMyAddresses_shouldReturnOnlyCurrentUsersAddresses() {
        // given
        mockCurrentProfile();
        when(addressRepository.findByUserProfile(profile))
                .thenReturn(List.of(address(profile, true), address(profile, false)));

        // when
        ApiResponse<List<AddressResponse>> response = addressService.getMyAddresses();

        // then
        assertThat(response.data()).hasSize(2);
        assertThat(response.data()).filteredOn(AddressResponse::isDefault).hasSize(1);
    }
}
