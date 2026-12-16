package com.hyperdata.proms.module.work.focus.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.focus.dto.CreateFocusSessionRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusQueryRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionListResult;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionResponse;
import com.hyperdata.proms.module.work.focus.service.FocusService;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FocusController implements FocusApi {

    private final FocusService focusService;

    @Override
    public RestResponse<List<FocusSessionResponse>> listSessions(LocalDate from, LocalDate to) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        FocusSessionListResult result = focusService.listSessions(
            currentUser, new FocusQueryRequest(from, to));
        return RestResponse.ok(result.sessions(), result.meta(), Messages.get("focus.list.retrieved"));
    }

    @Override
    public RestResponse<FocusSessionResponse> save(
        String idempotencyKey,
        CreateFocusSessionRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        FocusSessionResponse response = focusService.save(currentUser, request, idempotencyKey);
        return RestResponse.created(response, Messages.get("focus.save.success"));
    }
}
