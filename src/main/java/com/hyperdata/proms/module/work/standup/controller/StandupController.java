package com.hyperdata.proms.module.work.standup.controller;

import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.standup.dto.CreateStandupRequest;
import com.hyperdata.proms.module.work.standup.dto.StandupDetailResponse;
import com.hyperdata.proms.module.work.standup.dto.StandupListResponse;
import com.hyperdata.proms.module.work.standup.dto.StandupTodayResponse;
import com.hyperdata.proms.module.work.standup.dto.StandupUpdateResponse;
import com.hyperdata.proms.module.work.standup.dto.UpdateStandupRequest;
import com.hyperdata.proms.module.work.standup.service.StandupService;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class StandupController implements StandupApi {

    private final StandupService standupService;

    @Override
    public RestResponse<StandupListResponse> getStandups() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(standupService.getStandups(currentUser),
            Messages.get("standup.list.retrieved"));
    }

    @Override
    @Deprecated
    public RestResponse<StandupTodayResponse> getToday() {
        return getTodayMobile();
    }

    @Override
    public RestResponse<StandupTodayResponse> getTodayMobile() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(standupService.getToday(currentUser),
            Messages.get("standup.today.retrieved"));
    }

    @Override
    public RestResponse<List<StandupDetailResponse>> getMyStandups(LocalDate from, LocalDate to) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(standupService.getMyStandups(currentUser, from, to),
            Messages.get("standup.mine.retrieved"));
    }

    @Override
    public RestResponse<StandupDetailResponse> createStandup(CreateStandupRequest request) {
        CreateStandupRequest.validator.validate(request).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(standupService.createStandup(currentUser, request),
            Messages.get("standup.created.success"));
    }

    @Override
    public RestResponse<StandupUpdateResponse> updateStandup(
        UUID standupId,
        String ifMatch,
        UpdateStandupRequest request) {
        UpdateStandupRequest.validator.validate(request).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            standupService.updateStandup(currentUser, standupId, ifMatch, request),
            Messages.get("standup.updated.success"));
    }
}
