package com.hyperdata.proms.module.identity.user.service;

import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.user.dto.UpdateUserProfileRequest;
import com.hyperdata.proms.module.identity.user.dto.UserProfileResponse;
import com.hyperdata.proms.module.identity.user.entity.User;
import com.hyperdata.proms.module.identity.user.repository.UserRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private static final String USER_NOT_FOUND_KEY = "user.not.found";

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(CurrentUser currentUser) {
        User user = userRepository.findById(currentUser.userId())
            .orElseThrow(() -> new ResourceNotFoundException(Messages.get(USER_NOT_FOUND_KEY)));
        return toResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(CurrentUser currentUser, UpdateUserProfileRequest request) {
        request.validateOrThrow();
        User user = userRepository.findById(currentUser.userId())
            .orElseThrow(() -> new ResourceNotFoundException(Messages.get(USER_NOT_FOUND_KEY)));

        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl().trim());
        }
        if (request.locale() != null) {
            user.setLocale(request.locale().trim());
        }
        if (request.timezone() != null) {
            user.setTimezone(request.timezone().trim());
        }
        user.setUpdatedAt(Instant.now());

        User saved = userRepository.save(user);
        return toResponse(saved);
    }

    private UserProfileResponse toResponse(User user) {
        return new UserProfileResponse(
            user.getId(),
            user.getEmail(),
            user.getFullName(),
            user.getAvatarUrl(),
            user.getLocale(),
            user.getTimezone());
    }
}
