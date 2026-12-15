package com.hyperdata.proms.module.identity.user.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.user.dto.MeResponse;
import com.hyperdata.proms.module.identity.user.dto.UpdateUserProfileRequest;
import com.hyperdata.proms.module.identity.user.dto.UserProfileResponse;
import com.hyperdata.proms.module.identity.user.service.UserProfileService;
import com.hyperdata.proms.module.identity.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class UserController implements UserApi {

    private final UserService userService;
    private final UserProfileService userProfileService;

    @Override
    public RestResponse<MeResponse> getMe() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(userService.getMe(currentUser), Messages.get("user.profile.retrieved"));
    }

    @Override
    public RestResponse<UserProfileResponse> getProfile() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(userProfileService.getProfile(currentUser), Messages.get("user.profile.retrieved"));
    }

    @Override
    public RestResponse<UserProfileResponse> updateProfile(UpdateUserProfileRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(userProfileService.updateProfile(currentUser, request),
            Messages.get("user.profile.updated"));
    }
}
