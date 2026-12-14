package com.hyperdata.proms.module.chat.message.service;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import com.hyperdata.proms.module.chat.message.constant.ChatMessageConstants;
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
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatMessageService {

    private final ChatMessageRepository messageRepository;
    private final ChatChannelClient chatChannelClient;
    private final UserClient userClient;
    private final ChatMessageMapper messageMapper;

    @Transactional(readOnly = true)
    public ChatMessagePageResponse listMessages(
        UUID tenantId, UUID userId, UUID channelId, UUID before, UUID after, Integer limit) {
        ChatChannelMembershipDto membership = requireMembership(channelId, userId, tenantId);

        int pageSize = resolveLimit(limit);
        Instant beforeCreatedAt = null;
        if (before != null) {
            beforeCreatedAt = messageRepository
                .findActiveMessageByIdAndChannelId(before, channelId)
                .map(m -> m.getCreatedAt().toInstant())
                .orElse(null);
        }

        Instant afterCreatedAt = null;
        if (after != null) {
            afterCreatedAt = messageRepository
                .findActiveMessageByIdAndChannelId(after, channelId)
                .map(m -> m.getCreatedAt().toInstant())
                .orElse(null);
        }

        List<ChatMessage> fetched = messageRepository.findActiveMessagesByChannelId(
            channelId,
            membership.clearedAt(),
            beforeCreatedAt,
            before,
            afterCreatedAt,
            after,
            PageRequest.of(0, pageSize + 1));

        boolean hasMore = fetched.size() > pageSize;
        List<ChatMessage> pageItems = hasMore ? fetched.subList(0, pageSize) : fetched;
        UUID nextBefore = hasMore && !pageItems.isEmpty() ? pageItems.getLast().getId() : null;

        Map<UUID, UserSummaryDto> userMap = Lookups.toMap(
            userClient.findSummariesByIds(Lookups.extractIds(pageItems, ChatMessage::getUserId)),
            UserSummaryDto::id);

        List<ChatMessageResponse> responses = pageItems.stream()
            .map(m -> messageMapper.toResponse(m, toSenderResponse(userMap.get(m.getUserId()))))
            .toList();

        return new ChatMessagePageResponse(responses, nextBefore, hasMore);
    }

    @Transactional
    public ChatMessageResponse sendMessage(
        UUID tenantId, UUID userId, UUID channelId, SendMessageRequest request) {
        YaviValidator.validateAndThrow(SendMessageRequest.VALIDATOR, request);
        requireMembership(channelId, userId, tenantId);

        if (request.parentId() != null) {
            messageRepository
                .findActiveMessageByIdAndChannelId(request.parentId(), channelId)
                .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", request.parentId()));
        }

        ChatMessage message = new ChatMessage();
        message.setTenantId(tenantId);
        message.setChannelId(channelId);
        message.setUserId(userId);
        message.setParentId(request.parentId());
        message.setText(request.text().trim());
        message.setFiles(request.files() != null ? request.files() : "[]");
        message.setTaskId(request.taskId());

        ChatMessage saved = messageRepository.save(message);
        return toEnrichedResponse(saved);
    }

    @Transactional
    public ChatMessageResponse editMessage(
        UUID tenantId, UUID userId, UUID messageId, EditMessageRequest request) {
        YaviValidator.validateAndThrow(EditMessageRequest.VALIDATOR, request);

        ChatMessage message = messageRepository
            .findActiveMessageById(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", messageId));

        requireMembership(message.getChannelId(), userId, tenantId);

        if (!message.getUserId().equals(userId)) {
            throw new BusinessException(
                CommonErrorCode.FORBIDDEN,
                ChatMessageConstants.MSG_FORBIDDEN_EDIT,
                HttpStatus.FORBIDDEN);
        }

        message.setText(request.text().trim());
        message.setEditedAt(OffsetDateTime.now());
        ChatMessage saved = messageRepository.save(message);
        return toEnrichedResponse(saved);
    }

    @Transactional
    public void deleteMessage(UUID tenantId, UUID userId, UUID messageId) {
        ChatMessage message = messageRepository
            .findActiveMessageById(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", messageId));

        requireMembership(message.getChannelId(), userId, tenantId);

        if (!message.getUserId().equals(userId)) {
            throw new BusinessException(
                CommonErrorCode.FORBIDDEN,
                ChatMessageConstants.MSG_FORBIDDEN_DELETE,
                HttpStatus.FORBIDDEN);
        }

        message.setDeletedAt(OffsetDateTime.now());
        messageRepository.save(message);
    }

    @Transactional
    public ChatMessageResponse togglePinMessage(UUID tenantId, UUID userId, UUID messageId) {
        ChatMessage message = messageRepository
            .findActiveMessageById(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", messageId));

        requireMembership(message.getChannelId(), userId, tenantId);

        boolean nextPinned = !message.isPinned();
        message.setPinned(nextPinned);
        if (nextPinned) {
            message.setPinnedAt(OffsetDateTime.now());
            message.setPinnedBy(userId);
        } else {
            message.setPinnedAt(null);
            message.setPinnedBy(null);
        }

        ChatMessage saved = messageRepository.save(message);
        return toEnrichedResponse(saved);
    }

    private ChatChannelMembershipDto requireMembership(UUID channelId, UUID userId, UUID tenantId) {
        ChatChannelMembershipDto membership = chatChannelClient.getMembership(channelId, userId, tenantId);
        if (!membership.isMember()) {
            throw new ResourceNotFoundException("ChatChannel", channelId);
        }
        return membership;
    }

    private int resolveLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            return ChatMessageConstants.DEFAULT_PAGE_LIMIT;
        }
        return Math.min(limit, ChatMessageConstants.MAX_PAGE_LIMIT);
    }

    private ChatMessageResponse toEnrichedResponse(ChatMessage message) {
        Map<UUID, UserSummaryDto> userMap = Lookups.toMap(
            userClient.findSummariesByIds(List.of(message.getUserId())), UserSummaryDto::id);
        return messageMapper.toResponse(message, toSenderResponse(userMap.get(message.getUserId())));
    }

    private MessageSenderResponse toSenderResponse(UserSummaryDto user) {
        if (user == null) {
            return null;
        }
        return new MessageSenderResponse(user.id(), user.name(), user.avatarUrl());
    }
}
