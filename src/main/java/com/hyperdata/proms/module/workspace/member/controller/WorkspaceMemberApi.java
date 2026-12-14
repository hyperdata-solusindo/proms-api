package com.hyperdata.proms.module.workspace.member.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.workspace.member.dto.InviteMemberRequest;
import com.hyperdata.proms.module.workspace.member.dto.WorkspaceInvitationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

@Tag(name = "Workspace Members", description = "Workspace member invitations and management")
@RequestMapping("/api/v1/workspace/members")
public interface WorkspaceMemberApi {

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        summary = "Invite a workspace member",
        description = "Creates a pending invitation for a new workspace member (admin/owner only)")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Invitation created"),
        @ApiResponse(responseCode = "400", description = "Validation error or duplicate pending invitation"),
        @ApiResponse(responseCode = "403", description = "Forbidden: requires ADMIN or OWNER role")
    })
    RestResponse<WorkspaceInvitationResponse> inviteMember(@RequestBody
    InviteMemberRequest request);
}
