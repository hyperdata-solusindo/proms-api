package com.hyperdata.proms.module.workspace.member.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.workspace.member.dto.InviteMemberRequest;
import com.hyperdata.proms.module.workspace.member.dto.WorkspaceInvitationResponse;
import com.hyperdata.proms.module.workspace.member.service.WorkspaceMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WorkspaceMemberController implements WorkspaceMemberApi {

    private final WorkspaceMemberService workspaceMemberService;

    @Override
    public RestResponse<WorkspaceInvitationResponse> inviteMember(InviteMemberRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(
            workspaceMemberService.inviteMember(
                currentUser.activeTenantId(), currentUser.userId(), currentUser.workspaceRole(), request),
            Messages.get("workspace.member.invite.created"));
    }
}
