package com.hyperdata.proms.module.chat.message.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import com.hyperdata.proms.module.chat.message.dto.ChatMessageResponse;
import com.hyperdata.proms.module.chat.message.dto.ForwardMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.MessageReactionGroupResponse;
import com.hyperdata.proms.module.chat.message.dto.MessageSenderResponse;
import com.hyperdata.proms.module.chat.message.dto.ReactMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.ReactMessageResponse;
import com.hyperdata.proms.module.chat.message.entity.ChatMessage;
import com.hyperdata.proms.module.chat.message.entity.ChatReaction;
import com.hyperdata.proms.module.chat.message.mapper.ChatMessageMapper;
import com.hyperdata.proms.module.chat.message.repository.ChatMessageRepository;
import com.hyperdata.proms.module.chat.message.repository.ChatReactionRepository;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChatMessageInteractionService")
class ChatMessageInteractionServiceTest {

    @Mock
    private ChatMessageRepository messageRepository;

    @Mock
    private ChatReactionRepository reactionRepository;

    @Mock
    private ChatChannelClient chatChannelClient;

    @Mock
    private UserClient userClient;

    @Mock
    private ChatMessageMapper messageMapper;

    @InjectMocks
    private ChatMessageInteractionService interactionService;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID sourceChannelId = UUID.randomUUID();
    private final UUID targetChannelId = UUID.randomUUID();
    private final UUID messageId = UUID.randomUUID();

    @Test
    @DisplayName("Given valid message and target channels, When forwardMessage, Then copies message to each target channel")
    void forwardMessage_copiesMessageToTargetChannels() {
        ChatMessage source = activeMessage(messageId, sourceChannelId, "Hello team", "[{\"name\":\"doc.pdf\"}]");
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(source));
        when(chatChannelClient.getMembership(sourceChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(chatChannelClient.getMembership(targetChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(messageRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(userClient.findSummariesByIds(List.of(userId)))
            .thenReturn(List.of(new UserSummaryDto(userId, "user@test.com", "Budi", null)));
        when(messageMapper.toResponse(any(ChatMessage.class), any(MessageSenderResponse.class)))
            .thenAnswer(inv -> {
                ChatMessage m = inv.getArgument(0);
                MessageSenderResponse s = inv.getArgument(1);
                return new ChatMessageResponse(
                    m.getId(), m.getChannelId(), m.getUserId(), s, m.getParentId(), m.getText(), m.getFiles(),
                    false, null, null, null, null, OffsetDateTime.now(), OffsetDateTime.now());
            });

        List<ChatMessageResponse> result = interactionService.forwardMessage(
            tenantId, userId, messageId, new ForwardMessageRequest(List.of(targetChannelId, targetChannelId)));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().channelId()).isEqualTo(targetChannelId);
        assertThat(result.getFirst().text()).isEqualTo("Hello team");
        assertThat(result.getFirst().files()).isEqualTo("[{\"name\":\"doc.pdf\"}]");
    }

    @Test
    @DisplayName("Given user is not a member of target channel, When forwardMessage, Then throws ResourceNotFoundException")
    void forwardMessage_whenNotMemberOfTarget_throwsNotFound() {
        ChatMessage source = activeMessage(messageId, sourceChannelId, "Hello", "[]");
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(source));
        when(chatChannelClient.getMembership(sourceChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(chatChannelClient.getMembership(targetChannelId, userId, tenantId))
            .thenReturn(membership(false));

        assertThatThrownBy(() -> interactionService.forwardMessage(
            tenantId, userId, messageId, new ForwardMessageRequest(List.of(targetChannelId))))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Given empty targetChannelIds, When forwardMessage, Then throws ValidationException")
    void forwardMessage_whenEmptyTargets_throwsValidationException() {
        assertThatThrownBy(() -> interactionService.forwardMessage(
            tenantId, userId, messageId, new ForwardMessageRequest(List.of())))
            .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Given no existing reaction, When toggleReaction, Then saves reaction and returns reacted=true")
    void toggleReaction_whenAbsent_addsReaction() {
        ChatMessage source = activeMessage(messageId, sourceChannelId, "Hello", "[]");
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(source));
        when(chatChannelClient.getMembership(sourceChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(reactionRepository.findReactionByMessageAndUserAndEmoji(tenantId, messageId, userId, "👍"))
            .thenReturn(Optional.empty());

        ReactMessageResponse response = interactionService.toggleReaction(
            tenantId, userId, messageId, new ReactMessageRequest("👍"));

        assertThat(response.reacted()).isTrue();
        assertThat(response.emoji()).isEqualTo("👍");
        verify(reactionRepository).save(any(ChatReaction.class));
    }

    @Test
    @DisplayName("Given existing reaction, When toggleReaction, Then deletes reaction and returns reacted=false")
    void toggleReaction_whenPresent_removesReaction() {
        ChatMessage source = activeMessage(messageId, sourceChannelId, "Hello", "[]");
        ChatReaction existing = new ChatReaction();
        existing.setId(UUID.randomUUID());
        existing.setTenantId(tenantId);
        existing.setMessageId(messageId);
        existing.setUserId(userId);
        existing.setEmoji("👍");

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(source));
        when(chatChannelClient.getMembership(sourceChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(reactionRepository.findReactionByMessageAndUserAndEmoji(tenantId, messageId, userId, "👍"))
            .thenReturn(Optional.of(existing));

        ReactMessageResponse response = interactionService.toggleReaction(
            tenantId, userId, messageId, new ReactMessageRequest("👍"));

        assertThat(response.reacted()).isFalse();
        verify(reactionRepository).delete(existing);
    }

    @Test
    @DisplayName("Given reactions on message, When getReactions, Then groups by emoji with enriched user summaries")
    void getReactions_returnsGroupedWithUsers() {
        ChatMessage source = activeMessage(messageId, sourceChannelId, "Hello", "[]");
        ChatReaction r1 = new ChatReaction();
        r1.setId(UUID.randomUUID());
        r1.setTenantId(tenantId);
        r1.setMessageId(messageId);
        r1.setUserId(userId);
        r1.setEmoji("🔥");

        when(messageRepository.findById(messageId)).thenReturn(Optional.of(source));
        when(chatChannelClient.getMembership(sourceChannelId, userId, tenantId))
            .thenReturn(membership(true));
        when(reactionRepository.findReactionsByMessageId(tenantId, messageId)).thenReturn(List.of(r1));
        when(userClient.findSummariesByIds(any()))
            .thenReturn(List.of(new UserSummaryDto(userId, "user@test.com", "Budi", "https://cdn/a.png")));

        List<MessageReactionGroupResponse> groups = interactionService.getReactions(tenantId, userId, messageId);

        assertThat(groups).hasSize(1);
        assertThat(groups.getFirst().emoji()).isEqualTo("🔥");
        assertThat(groups.getFirst().count()).isEqualTo(1);
        assertThat(groups.getFirst().users().getFirst().name()).isEqualTo("Budi");
    }

    private ChatMessage activeMessage(UUID id, UUID channelId, String text, String files) {
        ChatMessage m = new ChatMessage();
        m.setId(id);
        m.setTenantId(tenantId);
        m.setChannelId(channelId);
        m.setUserId(userId);
        m.setText(text);
        m.setFiles(files);
        return m;
    }

    private ChatChannelMembershipDto membership(boolean isMember) {
        return new ChatChannelMembershipDto(isMember, null);
    }
}
