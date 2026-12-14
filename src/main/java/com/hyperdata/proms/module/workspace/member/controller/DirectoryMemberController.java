package com.hyperdata.proms.module.workspace.member.controller;

import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.workspace.member.dto.DirectoryMemberResponse;
import com.hyperdata.proms.module.workspace.member.service.WorkspaceMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DirectoryMemberController implements DirectoryMemberApi {

    private final WorkspaceMemberService workspaceMemberService;

    @Override
    public RestResponse<PageResponse<DirectoryMemberResponse>> searchMembers(String query, int page, int size) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            workspaceMemberService.searchDirectoryMembers(currentUser.activeTenantId(), query, page, size));
    }
}
