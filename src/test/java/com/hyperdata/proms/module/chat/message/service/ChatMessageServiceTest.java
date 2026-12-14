package com.hyperdata.proms.module.chat.message.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import com.hyperdata.proms.module.chat.message.dto.ChatMessagePageResponse;
import com.hyperdata.proms.module.chat.message.dto.ChatMessageResponse;
import com.hyperdata.proms.module.chat.message.dto.EditMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.MessageSenderResponse;
import com.hyperdata.proms.module.chat.message.dto.SendMessageRequest;
import com.hyperdata.proms.module.chat.message.entity.ChatMessage;
import com.hyperdata.proms.module.chat.message.mapper.ChatMessageMapper;
import com.hyperdata.proms.module.chat.message.repository.ChatMessageRepository;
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
class ChatMessageServiceTest {

    @Mock
    private ChatMessageRepository messageRepository;
    @Mock
    private ChatChannelClient chatChannelClient;
    @Mock
    private UserClient userClient;
    @Mock
    private ChatMessageMapper messageMapper;

    @InjectMocks
    private ChatMessageService chatMessageService;

    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID otherUserId = UUID.randomUUID();
    private final UUID channelId = UUID.randomUUID();
    private final UUID messageId = UUID.randomUUID();

    @Test
    @DisplayName("Given channel member, When listing messages, Then returns cursor-paginated messages")
    void givenChannelMember_whenListingMessages_thenReturnsPaginatedMessages() {
        ChatMessage msg = createMessage(messageId, userId, "Halo");
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));
        when(messageRepository.findActiveMessagesByChannelId(any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(List.of(msg));
        when(userClient.findSummariesByIds(any()))
            .thenReturn(List.of(new UserSummaryDto(userId, "Budi", "budi@example.com", null)));
        ChatMessageResponse expected = new ChatMessageResponse(
            messageId,
            channelId,
            userId,
            new MessageSenderResponse(userId, "Budi", null),
            null,
            "Halo",
            "[]",
            false,
            null,
            null,
            null,
            null,
            msg.getCreatedAt(),
            msg.getUpdatedAt());
        when(messageMapper.toResponse(any(), any())).thenReturn(expected);

        ChatMessagePageResponse result = chatMessageService.listMessages(tenantId, userId, channelId, null, null, 20);

        assertThat(result.items()).hasSize(1);
        assertThat(result.hasMore()).isFalse();
        assertThat(result.nextBefore()).isNull();
    }

    @Test
    @DisplayName("Given non-member, When listing messages, Then throws ResourceNotFoundException (IDOR 404)")
    void givenNonMember_whenListingMessages_thenThrowsNotFound() {
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(false, null));

        assertThatThrownBy(
            () -> chatMessageService.listMessages(tenantId, userId, channelId, null, null, 20))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Given valid request, When sending message, Then saves and returns enriched response")
    void givenValidRequest_whenSendingMessage_thenSavesAndReturnsResponse() {
        SendMessageRequest request = new SendMessageRequest("Halo tim", null, null, null);
        ChatMessage saved = createMessage(messageId, userId, "Halo tim");
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));
        when(messageRepository.save(any(ChatMessage.class))).thenReturn(saved);
        when(userClient.findSummariesByIds(any())).thenReturn(List.of());
        when(messageMapper.toResponse(any(), any()))
            .thenReturn(
                new ChatMessageResponse(
                    messageId, channelId, userId, null, null, "Halo tim", "[]", false, null, null, null,
                    null, saved.getCreatedAt(), saved.getUpdatedAt()));

        ChatMessageResponse result = chatMessageService.sendMessage(tenantId, userId, channelId, request);

        assertThat(result.text()).isEqualTo("Halo tim");
        verify(messageRepository).save(any(ChatMessage.class));
    }

    @Test
    @DisplayName("Given non-sender, When editing message, Then throws BusinessException FORBIDDEN")
    void givenNonSender_whenEditingMessage_thenThrowsForbidden() {
        ChatMessage existing = createMessage(messageId, otherUserId, "Original");
        when(messageRepository.findActiveMessageById(messageId)).thenReturn(Optional.of(existing));
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));

        assertThatThrownBy(
            () -> chatMessageService.editMessage(
                tenantId, userId, messageId, new EditMessageRequest("Edited")))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Given non-sender, When deleting message, Then throws BusinessException FORBIDDEN")
    void givenNonSender_whenDeletingMessage_thenThrowsForbidden() {
        ChatMessage existing = createMessage(messageId, otherUserId, "Original");
        when(messageRepository.findActiveMessageById(messageId)).thenReturn(Optional.of(existing));
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));

        assertThatThrownBy(() -> chatMessageService.deleteMessage(tenantId, userId, messageId))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Given channel member, When toggling pin on unpinned message, Then pins message")
    void givenChannelMember_whenTogglingPin_thenPinsMessage() {
        ChatMessage existing = createMessage(messageId, otherUserId, "Important");
        when(messageRepository.findActiveMessageById(messageId)).thenReturn(Optional.of(existing));
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));
        when(messageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userClient.findSummariesByIds(any())).thenReturn(List.of());
        when(messageMapper.toResponse(any(), any()))
            .thenAnswer(
                inv -> {
                    ChatMessage m = inv.getArgument(0);
                    return new ChatMessageResponse(
                        m.getId(), m.getChannelId(), m.getUserId(), null, null, m.getText(), m.getFiles(),
                        m.isPinned(), m.getPinnedAt(), m.getPinnedBy(), m.getTaskId(), m.getEditedAt(),
                        m.getCreatedAt(), m.getUpdatedAt());
                });

        ChatMessageResponse result = chatMessageService.togglePinMessage(tenantId, userId, messageId);

        assertThat(result.isPinned()).isTrue();
        assertThat(result.pinnedBy()).isEqualTo(userId);
    }

    private ChatMessage createMessage(UUID id, UUID senderId, String text) {
        ChatMessage msg = new ChatMessage();
        msg.setId(id);
        msg.setTenantId(tenantId);
        msg.setChannelId(channelId);
        msg.setUserId(senderId);
        msg.setText(text);
        msg.setFiles("[]");
        msg.setCreatedAt(OffsetDateTime.now());
        msg.setUpdatedAt(OffsetDateTime.now());
        return msg;
    }
}
