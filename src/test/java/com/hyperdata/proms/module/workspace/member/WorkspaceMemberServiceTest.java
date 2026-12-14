package com.hyperdata.proms.module.workspace.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.DuplicateResourceException;
import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceInvitationStatus;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import com.hyperdata.proms.module.workspace.member.dto.DirectoryMemberResponse;
import com.hyperdata.proms.module.workspace.member.dto.InviteMemberRequest;
import com.hyperdata.proms.module.workspace.member.dto.WorkspaceInvitationResponse;
import com.hyperdata.proms.module.workspace.member.entity.WorkspaceInvitation;
import com.hyperdata.proms.module.workspace.member.mapper.WorkspaceInvitationMapper;
import com.hyperdata.proms.module.workspace.member.repository.WorkspaceInvitationRepository;
import com.hyperdata.proms.module.workspace.member.service.WorkspaceMemberService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class WorkspaceMemberServiceTest {

    @Mock
    private UserClient userClient;

    @Mock
    private WorkspaceInvitationRepository invitationRepository;

    @Spy
    private WorkspaceInvitationMapper invitationMapper = Mappers.getMapper(WorkspaceInvitationMapper.class);

    @InjectMocks
    private WorkspaceMemberService workspaceMemberService;

    @Test
    @DisplayName("Given active tenant users, When searching directory with query, Then returns filtered paginated members")
    void shouldFilterDirectoryMembersByQuery() {
        UUID tenantId = UUID.randomUUID();
        when(userClient.findActiveSummariesByTenantId(tenantId))
            .thenReturn(List.of(
                new UserSummaryDto(UUID.randomUUID(), "Budi Santoso", "budi@example.com", null),
                new UserSummaryDto(UUID.randomUUID(), "Siti Aminah", "siti@example.com", null)));

        PageResponse<DirectoryMemberResponse> result = workspaceMemberService.searchDirectoryMembers(tenantId, "budi",
            0, 10);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().email()).isEqualTo("budi@example.com");
    }

    @Test
    @DisplayName("Given admin user and valid request, When inviting member, Then saves PENDING invitation")
    void shouldCreatePendingInvitationWhenAdmin() {
        UUID tenantId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        InviteMemberRequest request = new InviteMemberRequest("siti@example.com", WorkspaceRole.MEMBER);

        when(invitationRepository.existsActiveInvitationByTenantAndEmail(
            any(UUID.class), any(String.class), any(Instant.class)))
            .thenReturn(false);
        when(invitationRepository.save(any(WorkspaceInvitation.class))).thenAnswer(inv -> {
            WorkspaceInvitation entity = inv.getArgument(0);
            entity.setId(UUID.randomUUID());
            entity.setCreatedAt(Instant.now());
            return entity;
        });

        WorkspaceInvitationResponse response = workspaceMemberService.inviteMember(tenantId, actorId,
            WorkspaceRole.ADMIN, request);

        assertThat(response.email()).isEqualTo("siti@example.com");
        assertThat(response.role()).isEqualTo(WorkspaceRole.MEMBER);
        assertThat(response.status()).isEqualTo(WorkspaceInvitationStatus.PENDING);
    }

    @Test
    @DisplayName("Given non-admin user, When inviting member, Then throws AccessDeniedException")
    void shouldRejectInviteWhenNotAdminOrOwner() {
        UUID tenantId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        InviteMemberRequest request = new InviteMemberRequest("siti@example.com", WorkspaceRole.MEMBER);

        assertThatThrownBy(() -> workspaceMemberService.inviteMember(tenantId, actorId, WorkspaceRole.MEMBER, request))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Given duplicate pending invitation, When inviting member, Then throws DuplicateResourceException")
    void shouldRejectDuplicatePendingInvitation() {
        UUID tenantId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        InviteMemberRequest request = new InviteMemberRequest("siti@example.com", WorkspaceRole.MEMBER);

        when(invitationRepository.existsActiveInvitationByTenantAndEmail(
            any(UUID.class), any(String.class), any(Instant.class)))
            .thenReturn(true);

        assertThatThrownBy(() -> workspaceMemberService.inviteMember(tenantId, actorId, WorkspaceRole.OWNER, request))
            .isInstanceOf(DuplicateResourceException.class);
    }
}
