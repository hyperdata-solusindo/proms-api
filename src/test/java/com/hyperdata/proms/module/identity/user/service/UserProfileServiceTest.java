package com.hyperdata.proms.module.identity.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.identity.user.dto.UpdateUserProfileRequest;
import com.hyperdata.proms.module.identity.user.dto.UserProfileResponse;
import com.hyperdata.proms.module.identity.user.entity.User;
import com.hyperdata.proms.module.identity.user.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserProfileService Tests")
class UserProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserProfileService service;
    private CurrentUser currentUser;
    private UUID userId;

    @BeforeEach
    void setUp() {
        service = new UserProfileService(userRepository);
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "budi@example.com", UUID.randomUUID(), "member", 1L);
    }

    @Test
    @DisplayName("Given authenticated user, when getProfile is called, then return profile")
    void givenAuthenticatedUser_whenGetProfile_thenReturnProfile() {
        User user = new User();
        user.setId(userId);
        user.setEmail("budi@example.com");
        user.setFullName("Budi Santoso");
        user.setLocale("id");
        user.setTimezone("Asia/Jakarta");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        UserProfileResponse res = service.getProfile(currentUser);

        assertThat(res.id()).isEqualTo(userId);
        assertThat(res.fullName()).isEqualTo("Budi Santoso");
        assertThat(res.timezone()).isEqualTo("Asia/Jakarta");
    }

    @Test
    @DisplayName("Given missing user, when getProfile is called, then throw ResourceNotFoundException")
    void givenMissingUser_whenGetProfile_thenThrowNotFound() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getProfile(currentUser))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Given valid update request, when updateProfile is called, then save and return updated profile")
    void givenValidUpdate_whenUpdateProfile_thenSaveAndReturn() {
        User user = new User();
        user.setId(userId);
        user.setEmail("budi@example.com");
        user.setFullName("Budi");
        user.setLocale("id");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateUserProfileRequest req = new UpdateUserProfileRequest("Budi Santoso", null, "en", "Asia/Jakarta");
        UserProfileResponse res = service.updateProfile(currentUser, req);

        assertThat(res.fullName()).isEqualTo("Budi Santoso");
        assertThat(res.locale()).isEqualTo("en");
        assertThat(res.timezone()).isEqualTo("Asia/Jakarta");
    }

    @Test
    @DisplayName("Given blank fullName, when updateProfile is called, then throw ValidationException")
    void givenBlankFullName_whenUpdateProfile_thenThrowValidationException() {
        UpdateUserProfileRequest req = new UpdateUserProfileRequest("   ", null, null, null);

        assertThatThrownBy(() -> service.updateProfile(currentUser, req))
            .isInstanceOf(ValidationException.class);
    }
}
