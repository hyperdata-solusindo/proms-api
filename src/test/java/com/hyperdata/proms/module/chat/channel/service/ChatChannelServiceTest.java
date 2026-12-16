package com.hyperdata.proms.module.chat.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.DuplicateResourceException;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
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
import com.hyperdata.proms.module.identity.client.dto.UserMembershipDto;
import com.hyperdata.proms.module.workspace.client.contract.WorkspaceMemberClient;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChatChannelService Unit Tests")
class ChatChannelServiceTest {

    @Mock
    private ChatChannelRepository channelRepository;

    @Mock
    private ChatChannelMemberRepository memberRepository;

    @Mock
    private WorkspaceMemberClient workspaceMemberClient;

    @Mock
    private UserClient userClient;

    @Spy
    private ChatChannelMapper mapper = Mappers.getMapper(ChatChannelMapper.class);

    @InjectMocks
    private ChatChannelService service;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @Test
    @DisplayName("Given active channels in tenant, When listChannels is called, Then returns mapped responses")
    void listChannels_returnsMappedResponses() {
        ChatChannel channel = ChatChannel.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .name("general")
            .slug("general")
            .scope(ChatChannelScope.WORKSPACE)
            .type(ChatChannelType.PUBLIC)
            .createdAt(Instant.now())
            .updatedAt(Instant.now())
            .build();

        when(channelRepository.findVisibleChannelsForUser(tenantId, userId)).thenReturn(List.of(channel));

        List<ChannelResponse> result = service.listChannels(tenantId, userId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().name()).isEqualTo("general");
    }

    @Test
    @DisplayName("Given valid CreateChannelRequest, When createChannel is called, Then saves channel and creator membership")
    void createChannel_validRequest_savesChannelAndCreator() {
        CreateChannelRequest request = new CreateChannelRequest(
            "Engineering", "Eng team", "Releases", ChatChannelScope.WORKSPACE, ChatChannelType.PUBLIC, null, null);

        UUID channelId = UUID.randomUUID();
        when(channelRepository.save(any(ChatChannel.class))).thenAnswer(inv -> {
            ChatChannel saved = inv.getArgument(0);
            saved.setId(channelId);
            saved.setCreatedAt(Instant.now());
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        ChannelResponse response = service.createChannel(tenantId, userId, request);

        assertThat(response.id()).isEqualTo(channelId);
        assertThat(response.slug()).isEqualTo("engineering");
        verify(memberRepository).save(any(ChatChannelMember.class));
    }

    @Test
    @DisplayName("Given board-scoped request without boardId, When createChannel is called, Then throws ValidationException")
    void createChannel_boardScopeWithoutBoardId_throwsValidationException() {
        CreateChannelRequest request = new CreateChannelRequest(
            "Board Chat", null, null, ChatChannelScope.BOARD, ChatChannelType.PUBLIC, null, null);

        assertThatThrownBy(() -> service.createChannel(tenantId, userId, request))
            .isInstanceOf(ValidationException.class);
        verify(channelRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given existing direct chat, When getOrCreateDirectChat is called, Then returns existing channel")
    void getOrCreateDirectChat_existing_returnsExisting() {
        UUID targetUserId = UUID.randomUUID();
        ChatChannel existing = ChatChannel.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .name("dm-" + userId + "-" + targetUserId)
            .scope(ChatChannelScope.WORKSPACE)
            .type(ChatChannelType.DIRECT_MESSAGE)
            .build();

        when(channelRepository.findDirectChannelBetweenUsers(
            tenantId, userId, targetUserId, ChatChannelType.DIRECT_MESSAGE))
            .thenReturn(Optional.of(existing));

        ChannelResponse response = service.getOrCreateDirectChat(tenantId, userId,
            new CreateDirectChatRequest(targetUserId));

        assertThat(response.id()).isEqualTo(existing.getId());
        verify(channelRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given channel not in tenant, When listChannelMembers is called, Then throws ResourceNotFoundException (404 IDOR defense)")
    void listChannelMembers_notFoundInTenant_throws404() {
        UUID channelId = UUID.randomUUID();
        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listChannelMembers(tenantId, channelId))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Given active channel with members, When listChannelMembers is called, Then enriches via WorkspaceMemberClient")
    void listChannelMembers_withMembers_enrichesProfiles() {
        UUID channelId = UUID.randomUUID();
        ChatChannel channel = ChatChannel.builder().id(channelId).tenantId(tenantId).name("general").build();
        ChatChannelMember member = ChatChannelMember.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .channelId(channelId)
            .userId(userId)
            .role(ChatChannelMemberRole.CREATOR)
            .joinedAt(Instant.now())
            .build();
        WorkspaceMemberDto profile = new WorkspaceMemberDto(userId, "Alex Rivera", "alex@example.com",
            "https://cdn.example.com/a.png");

        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.of(channel));
        when(memberRepository.findActiveMembersByChannelId(channelId, tenantId))
            .thenReturn(List.of(member));
        when(workspaceMemberClient.findMembersByIds(Set.of(userId))).thenReturn(List.of(profile));

        List<ChannelMemberResponse> result = service.listChannelMembers(tenantId, channelId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().name()).isEqualTo("Alex Rivera");
        assertThat(result.getFirst().email()).isEqualTo("alex@example.com");
    }

    @Test
    @DisplayName("Given active membership, When markAsRead is called, Then updates lastReadAt and saves")
    void markAsRead_activeMembership_updatesLastReadAt() {
        UUID channelId = UUID.randomUUID();
        ChatChannelMember member = ChatChannelMember.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .channelId(channelId)
            .userId(userId)
            .build();

        when(memberRepository.findActiveMembership(channelId, userId, tenantId))
            .thenReturn(Optional.of(member));

        service.markAsRead(tenantId, userId, channelId);

        assertThat(member.getLastReadAt()).isNotNull();
        verify(memberRepository).save(member);
    }

    @Test
    @DisplayName("Given active membership, When hideChannel is called, Then updates hiddenAt and saves")
    void hideChannel_activeMembership_updatesHiddenAt() {
        UUID channelId = UUID.randomUUID();
        ChatChannelMember member = ChatChannelMember.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .channelId(channelId)
            .userId(userId)
            .build();

        when(memberRepository.findActiveMembership(channelId, userId, tenantId))
            .thenReturn(Optional.of(member));

        service.hideChannel(tenantId, userId, channelId);

        assertThat(member.getHiddenAt()).isNotNull();
        verify(memberRepository).save(member);
    }

    @Test
    @DisplayName("Given active membership, When clearChannel is called, Then updates clearedAt and saves")
    void clearChannel_activeMembership_updatesClearedAt() {
        UUID channelId = UUID.randomUUID();
        ChatChannelMember member = ChatChannelMember.builder()
            .id(UUID.randomUUID())
            .tenantId(tenantId)
            .channelId(channelId)
            .userId(userId)
            .build();

        when(memberRepository.findActiveMembership(channelId, userId, tenantId))
            .thenReturn(Optional.of(member));

        service.clearChannel(tenantId, userId, channelId);

        assertThat(member.getClearedAt()).isNotNull();
        verify(memberRepository).save(member);
    }

    @Test
    @DisplayName("Given non-member or cross-tenant user, When markAsRead is called, Then throws ResourceNotFoundException")
    void markAsRead_notMember_throwsNotFound() {
        UUID channelId = UUID.randomUUID();
        when(memberRepository.findActiveMembership(channelId, userId, tenantId))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(tenantId, userId, channelId))
            .isInstanceOf(ResourceNotFoundException.class);
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given active caller and eligible user, When addChannelMember is called, Then saves MEMBER membership")
    void addChannelMember_eligible_savesMembership() {
        UUID channelId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        AddChannelMemberRequest request = new AddChannelMemberRequest(targetUserId);

        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.of(ChatChannel.builder().id(channelId).tenantId(tenantId).build()));
        when(memberRepository.existsActiveMembership(channelId, userId, tenantId)).thenReturn(true);
        when(userClient.resolveUserMembership(targetUserId, Optional.of(tenantId)))
            .thenReturn(Optional.of(new UserMembershipDto(tenantId, "member")));
        when(memberRepository.existsActiveMembership(channelId, targetUserId, tenantId)).thenReturn(false);

        service.addChannelMember(tenantId, userId, channelId, request);

        verify(memberRepository).save(any(ChatChannelMember.class));
    }

    @Test
    @DisplayName("Given caller not an active member, When addChannelMember is called, Then throws ResourceNotFoundException")
    void addChannelMember_callerNotMember_throws404() {
        UUID channelId = UUID.randomUUID();
        AddChannelMemberRequest request = new AddChannelMemberRequest(UUID.randomUUID());

        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.of(ChatChannel.builder().id(channelId).tenantId(tenantId).build()));
        when(memberRepository.existsActiveMembership(channelId, userId, tenantId)).thenReturn(false);

        assertThatThrownBy(() -> service.addChannelMember(tenantId, userId, channelId, request))
            .isInstanceOf(ResourceNotFoundException.class);
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given target already active, When addChannelMember is called, Then throws DuplicateResourceException")
    void addChannelMember_duplicate_throws409() {
        UUID channelId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        AddChannelMemberRequest request = new AddChannelMemberRequest(targetUserId);

        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.of(ChatChannel.builder().id(channelId).tenantId(tenantId).build()));
        when(memberRepository.existsActiveMembership(channelId, userId, tenantId)).thenReturn(true);
        when(userClient.resolveUserMembership(targetUserId, Optional.of(tenantId)))
            .thenReturn(Optional.of(new UserMembershipDto(tenantId, "member")));
        when(memberRepository.existsActiveMembership(channelId, targetUserId, tenantId)).thenReturn(true);

        assertThatThrownBy(() -> service.addChannelMember(tenantId, userId, channelId, request))
            .isInstanceOf(DuplicateResourceException.class);
        verify(memberRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given target from another tenant, When addChannelMember is called, Then throws ResourceNotFoundException")
    void addChannelMember_crossTenantTarget_throws404() {
        UUID channelId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        AddChannelMemberRequest request = new AddChannelMemberRequest(targetUserId);

        when(channelRepository.findActiveChannelByIdAndTenantId(channelId, tenantId))
            .thenReturn(Optional.of(ChatChannel.builder().id(channelId).tenantId(tenantId).build()));
        when(memberRepository.existsActiveMembership(channelId, userId, tenantId)).thenReturn(true);
        when(userClient.resolveUserMembership(targetUserId, Optional.of(tenantId)))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.addChannelMember(tenantId, userId, channelId, request))
            .isInstanceOf(ResourceNotFoundException.class);
        verify(memberRepository, never()).save(any());
    }
}
