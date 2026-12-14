package com.hyperdata.proms.module.workspace.member.service;

import com.hyperdata.proms.common.exception.DuplicateResourceException;
import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import com.hyperdata.proms.module.workspace.member.dto.DirectoryMemberResponse;
import com.hyperdata.proms.module.workspace.member.dto.InviteMemberRequest;
import com.hyperdata.proms.module.workspace.member.dto.WorkspaceInvitationResponse;
import com.hyperdata.proms.module.workspace.member.entity.WorkspaceInvitation;
import com.hyperdata.proms.module.workspace.member.mapper.WorkspaceInvitationMapper;
import com.hyperdata.proms.module.workspace.member.repository.WorkspaceInvitationRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkspaceMemberService {

    private static final Set<String> INVITE_ALLOWED_ROLES = Set.of(WorkspaceRole.OWNER, WorkspaceRole.ADMIN);
    private static final long INVITATION_TTL_DAYS = 7L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserClient userClient;
    private final WorkspaceInvitationRepository invitationRepository;
    private final WorkspaceInvitationMapper invitationMapper;

    @Transactional(readOnly = true)
    public PageResponse<DirectoryMemberResponse> searchDirectoryMembers(
        UUID tenantId, String query, int page, int size) {
        List<UserSummaryDto> activeUsers = userClient.findActiveSummariesByTenantId(tenantId);
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        List<DirectoryMemberResponse> filtered = activeUsers.stream()
            .filter(user -> normalizedQuery.isEmpty()
                || (user.name() != null && user.name().toLowerCase(Locale.ROOT).contains(normalizedQuery))
                || (user.email() != null && user.email().toLowerCase(Locale.ROOT).contains(normalizedQuery)))
            .map(user -> new DirectoryMemberResponse(user.id(), user.name(), user.email(), user.avatarUrl()))
            .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        int fromIndex = Math.min(safePage * safeSize, filtered.size());
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());

        List<DirectoryMemberResponse> pageContent = filtered.subList(fromIndex, toIndex);
        return PageResponse.from(new PageImpl<>(pageContent, PageRequest.of(safePage, safeSize), filtered.size()));
    }

    @Transactional
    public WorkspaceInvitationResponse inviteMember(
        UUID tenantId, UUID actorUserId, String actorRole, InviteMemberRequest request) {
        if (actorRole == null || !INVITE_ALLOWED_ROLES.contains(actorRole.toLowerCase(Locale.ROOT))) {
            throw new AccessDeniedException(Messages.get("workspace.member.invite.forbidden"));
        }

        YaviValidator.validateAndThrow(InviteMemberRequest.VALIDATOR, request);

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        Instant now = Instant.now();
        if (invitationRepository.existsActiveInvitationByTenantAndEmail(tenantId, normalizedEmail, now)) {
            throw new DuplicateResourceException(Messages.get("workspace.member.invite.duplicate"));
        }

        WorkspaceInvitation invitation = new WorkspaceInvitation();
        invitation.setTenantId(tenantId);
        invitation.setEmail(normalizedEmail);
        invitation.setWorkspaceRole(request.role().trim().toLowerCase(Locale.ROOT));
        invitation.setTokenHash(generateTokenHash());
        invitation.setInvitedBy(actorUserId);
        invitation.setExpiresAt(now.plus(INVITATION_TTL_DAYS, ChronoUnit.DAYS));

        WorkspaceInvitation saved = invitationRepository.save(invitation);
        return invitationMapper.toResponse(saved);
    }

    private String generateTokenHash() {
        byte[] raw = new byte[32];
        SECURE_RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
