package com.hyperdata.proms.module.chat.channel.service;

import com.hyperdata.proms.common.exception.DuplicateResourceException;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelMemberRole;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelScope;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelType;
import com.hyperdata.proms.module.chat.channel.dto.AddChannelMemberRequest;
import com.hyperdata.proms.module.chat.channel.dto.ChannelMemberResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelResponse;
import com.hyperdata.proms.module.chat.channel.dto.CreateChannelRequest;
import com.hyperdata.proms.module.chat.channel.dto.CreateDirectChatRequest;
import com.hyperdata.proms.module.chat.channel.entity.ChatChannel;
import com.hyperdata.proms.module.chat.channel.entity.ChatChannelMember;
import com.hyperdata.proms.module.chat.channel.mapper.ChatChannelMapper;
import com.hyperdata.proms.module.chat.channel.repository.ChatChannelMemberRepository;
import com.hyperdata.proms.module.chat.channel.repository.ChatChannelRepository;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.workspace.client.contract.WorkspaceMemberClient;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatChannelService {

    private final ChatChannelRepository channelRepository;
    private final ChatChannelMemberRepository memberRepository;
    private final WorkspaceMemberClient workspaceMemberClient;
    private final UserClient userClient;
    private final BoardClient boardClient;
    private final ChatChannelMapper mapper;

    @Transactional(readOnly = true)
    public List<ChannelResponse> listChannels(UUID tenantId, UUID userId) {
        return channelRepository.findVisibleChannelsForUser(tenantId, userId)
            .stream()
            .map(mapper::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<ChannelResponse> listChannelsByBoard(UUID tenantId, UUID userId, UUID boardId) {
        if (!boardClient.hasAccess(boardId, userId)) {
            throw new ResourceNotFoundException("Board", boardId);
        }
        return channelRepository.findVisibleBoardChannelsForUser(tenantId, boardId, userId)
            .stream()
            .map(mapper::toResponse)
            .toList();
    }

    @Transactional
    public ChannelResponse createChannel(UUID tenantId, UUID userId, CreateChannelRequest request) {
        YaviValidator.validateAndThrow(CreateChannelRequest.VALIDATOR, request);

        String slug = toSlug(request.name());
        ChatChannel channel = ChatChannel.builder()
            .tenantId(tenantId)
            .boardId(request.boardId())
            .workstreamId(request.workstreamId())
            .name(request.name().trim())
            .slug(slug)
            .description(request.description() != null ? request.description() : "")
            .topic(request.topic() != null ? request.topic() : "")
            .scope(request.scope())
            .type(request.type())
            .createdBy(userId)
            .build();

        ChatChannel saved = channelRepository.save(channel);

        ChatChannelMember creatorMember = ChatChannelMember.builder()
            .tenantId(tenantId)
            .channelId(saved.getId())
            .userId(userId)
            .role(ChatChannelMemberRole.CREATOR)
            .build();
        memberRepository.save(creatorMember);

        return mapper.toResponse(saved);
    }

    @Transactional
    public ChannelResponse getOrCreateDirectChat(
        UUID tenantId, UUID userId, CreateDirectChatRequest request) {
        YaviValidator.validateAndThrow(CreateDirectChatRequest.VALIDATOR, request);

        return channelRepository
            .findDirectChannelBetweenUsers(
                tenantId, userId, request.targetUserId(), ChatChannelType.DIRECT_MESSAGE)
            .map(mapper::toResponse)
            .orElseGet(() -> createDirectChannel(tenantId, userId, request.targetUserId()));
    }

    @Transactional(readOnly = true)
    public List<ChannelMemberResponse> listChannelMembers(UUID tenantId, UUID channelId) {
        channelRepository
            .findActiveChannelByIdAndTenantId(channelId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatChannel", channelId));

        List<ChatChannelMember> members = memberRepository.findActiveMembersByChannelId(channelId, tenantId);
        if (members.isEmpty()) {
            return List.of();
        }

        Set<UUID> userIds = Lookups.extractIds(members, ChatChannelMember::getUserId);
        Map<UUID, WorkspaceMemberDto> profileMap = Lookups.toMap(
            workspaceMemberClient.findMembersByIds(userIds), WorkspaceMemberDto::id);

        return members.stream()
            .map(member -> mapper.toMemberResponse(member, profileMap.get(member.getUserId())))
            .toList();
    }

    @Transactional
    public void addChannelMember(
        UUID tenantId,
        UUID userId,
        UUID channelId,
        AddChannelMemberRequest request) {
        YaviValidator.validateAndThrow(AddChannelMemberRequest.VALIDATOR, request);

        channelRepository
            .findActiveChannelByIdAndTenantId(channelId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatChannel", channelId));

        if (!memberRepository.existsActiveMembership(channelId, userId, tenantId)) {
            throw new ResourceNotFoundException("ChatChannelMember", channelId);
        }
        if (userClient.resolveUserMembership(request.userId(), Optional.of(tenantId)).isEmpty()) {
            throw new ResourceNotFoundException("User", request.userId());
        }
        if (memberRepository.existsActiveMembership(channelId, request.userId(), tenantId)) {
            throw new DuplicateResourceException(
                Messages.get("chat.channel.member.add.duplicate"));
        }

        memberRepository.save(ChatChannelMember.builder()
            .tenantId(tenantId)
            .channelId(channelId)
            .userId(request.userId())
            .role(ChatChannelMemberRole.MEMBER)
            .build());
    }

    private ChannelResponse createDirectChannel(UUID tenantId, UUID userId, UUID targetUserId) {
        ChatChannel channel = ChatChannel.builder()
            .tenantId(tenantId)
            .name("dm-" + userId + "-" + targetUserId)
            .scope(ChatChannelScope.WORKSPACE)
            .type(ChatChannelType.DIRECT_MESSAGE)
            .createdBy(userId)
            .build();

        ChatChannel saved = channelRepository.save(channel);

        memberRepository.save(ChatChannelMember.builder()
            .tenantId(tenantId)
            .channelId(saved.getId())
            .userId(userId)
            .role(ChatChannelMemberRole.MEMBER)
            .build());

        if (!userId.equals(targetUserId)) {
            memberRepository.save(ChatChannelMember.builder()
                .tenantId(tenantId)
                .channelId(saved.getId())
                .userId(targetUserId)
                .role(ChatChannelMemberRole.MEMBER)
                .build());
        }

        return mapper.toResponse(saved);
    }

    @Transactional
    public void markAsRead(UUID tenantId, UUID userId, UUID channelId) {
        ChatChannelMember member = findActiveMembershipOrThrow(tenantId, userId, channelId);
        member.setLastReadAt(Instant.now());
        memberRepository.save(member);
    }

    @Transactional
    public void hideChannel(UUID tenantId, UUID userId, UUID channelId) {
        ChatChannelMember member = findActiveMembershipOrThrow(tenantId, userId, channelId);
        member.setHiddenAt(Instant.now());
        memberRepository.save(member);
    }

    @Transactional
    public void clearChannel(UUID tenantId, UUID userId, UUID channelId) {
        ChatChannelMember member = findActiveMembershipOrThrow(tenantId, userId, channelId);
        member.setClearedAt(Instant.now());
        memberRepository.save(member);
    }

    private ChatChannelMember findActiveMembershipOrThrow(UUID tenantId, UUID userId, UUID channelId) {
        return memberRepository.findActiveMembership(channelId, userId, tenantId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatChannelMember", channelId));
    }

    private String toSlug(String name) {
        if (name == null) {
            return "";
        }
        return name.trim()
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");
    }
}
