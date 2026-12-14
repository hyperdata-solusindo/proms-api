package com.hyperdata.proms.module.workspace.member.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Locale;
import java.util.Set;

@Schema(description = "Request payload to invite a member to the workspace")
public record InviteMemberRequest(
    @Schema(description = "Invitee email address", example = "siti@example.com")
    String email,
    @Schema(description = "Assigned workspace role", example = "member")
    String role) {

    private static final Set<String> ALLOWED_ROLES = Set.of(WorkspaceRole.ADMIN, WorkspaceRole.FINANCE,
        WorkspaceRole.MEMBER);

    public static final Validator<InviteMemberRequest> VALIDATOR = ValidatorBuilder.<InviteMemberRequest>of()
        .constraint(InviteMemberRequest::email, "email", c -> c.notBlank().email().lessThanOrEqual(255))
        .constraint(
            InviteMemberRequest::role,
            "role",
            c -> c.notBlank()
                .predicate(
                    r -> ALLOWED_ROLES.contains(r.trim().toLowerCase(Locale.ROOT)),
                    "role.invalid",
                    "Role must be admin, finance, or member"))
        .build();
}
