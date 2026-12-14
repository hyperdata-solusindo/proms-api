package com.hyperdata.proms.module.workspace.member.mapper;

import com.hyperdata.proms.module.workspace.member.constant.WorkspaceInvitationStatus;
import com.hyperdata.proms.module.workspace.member.dto.WorkspaceInvitationResponse;
import com.hyperdata.proms.module.workspace.member.entity.WorkspaceInvitation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface WorkspaceInvitationMapper {

    @Mapping(target = "role", source = "workspaceRole")
    @Mapping(target = "status", constant = WorkspaceInvitationStatus.PENDING)
    WorkspaceInvitationResponse toResponse(WorkspaceInvitation invitation);
}
