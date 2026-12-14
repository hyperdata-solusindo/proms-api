package com.hyperdata.proms.module.chat.message.service;

import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.validation.YaviValidator;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatMessageInteractionService {

    private final ChatMessageRepository messageRepository;
    private final ChatReactionRepository reactionRepository;
    private final ChatChannelClient chatChannelClient;
    private final UserClient userClient;
    private final ChatMessageMapper messageMapper;

    @Transactional
    public List<ChatMessageResponse> forwardMessage(
        UUID tenantId, UUID userId, UUID messageId, ForwardMessageRequest request) {
        YaviValidator.validateAndThrow(ForwardMessageRequest.VALIDATOR, request);

        ChatMessage source = requireAccessibleMessage(tenantId, userId, messageId);
        List<UUID> distinctTargets = request.targetChannelIds().stream().distinct().toList();
        for (UUID targetChannelId : distinctTargets) {
            requireMembership(targetChannelId, userId, tenantId);
        }

        List<ChatMessage> forwardedMessages = new ArrayList<>(distinctTargets.size());
        for (UUID targetChannelId : distinctTargets) {
            ChatMessage copy = new ChatMessage();
            copy.setTenantId(tenantId);
            copy.setChannelId(targetChannelId);
            copy.setUserId(userId);
            copy.setText(source.getText());
            copy.setFiles(source.getFiles());
            copy.setPinned(false);
            forwardedMessages.add(copy);
        }

        List<ChatMessage> saved = messageRepository.saveAll(forwardedMessages);
        Map<UUID, UserSummaryDto> userMap = Lookups.toMap(
            userClient.findSummariesByIds(List.of(userId)),
            UserSummaryDto::id);
        MessageSenderResponse sender = toSenderResponse(userMap.get(userId), userId);

        return saved.stream()
            .map(msg -> messageMapper.toResponse(msg, sender))
            .toList();
    }

    @Transactional
    public ReactMessageResponse toggleReaction(
        UUID tenantId, UUID userId, UUID messageId, ReactMessageRequest request) {
        YaviValidator.validateAndThrow(ReactMessageRequest.VALIDATOR, request);
        requireAccessibleMessage(tenantId, userId, messageId);

        String emoji = request.emoji().trim();
        Optional<ChatReaction> existing = reactionRepository.findReactionByMessageAndUserAndEmoji(tenantId, messageId,
            userId, emoji);

        if (existing.isPresent()) {
            reactionRepository.delete(existing.get());
            return new ReactMessageResponse(messageId, emoji, false);
        }

        ChatReaction reaction = new ChatReaction();
        reaction.setTenantId(tenantId);
        reaction.setMessageId(messageId);
        reaction.setUserId(userId);
        reaction.setEmoji(emoji);
        reactionRepository.save(reaction);

        return new ReactMessageResponse(messageId, emoji, true);
    }

    @Transactional(readOnly = true)
    public List<MessageReactionGroupResponse> getReactions(UUID tenantId, UUID userId, UUID messageId) {
        requireAccessibleMessage(tenantId, userId, messageId);

        List<ChatReaction> reactions = reactionRepository.findReactionsByMessageId(tenantId, messageId);
        if (reactions.isEmpty()) {
            return List.of();
        }

        Map<UUID, UserSummaryDto> userMap = Lookups.toMap(
            userClient.findSummariesByIds(Lookups.extractIds(reactions, ChatReaction::getUserId)),
            UserSummaryDto::id);

        Map<String, List<MessageSenderResponse>> grouped = new LinkedHashMap<>();
        for (ChatReaction reaction : reactions) {
            MessageSenderResponse sender = toSenderResponse(userMap.get(reaction.getUserId()), reaction.getUserId());
            grouped.computeIfAbsent(reaction.getEmoji(), k -> new ArrayList<>()).add(sender);
        }

        return grouped.entrySet()
            .stream()
            .map(entry -> new MessageReactionGroupResponse(entry.getKey(), entry.getValue().size(), entry.getValue()))
            .toList();
    }

    private ChatMessage requireAccessibleMessage(UUID tenantId, UUID userId, UUID messageId) {
        ChatMessage message = messageRepository
            .findById(messageId)
            .filter(m -> m.getTenantId().equals(tenantId) && m.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("ChatMessage", messageId));
        requireMembership(message.getChannelId(), userId, tenantId);
        return message;
    }

    private void requireMembership(UUID channelId, UUID userId, UUID tenantId) {
        ChatChannelMembershipDto membership = chatChannelClient.getMembership(channelId, userId, tenantId);
        if (!membership.isMember()) {
            throw new ResourceNotFoundException("ChatChannel", channelId);
        }
    }

    private MessageSenderResponse toSenderResponse(UserSummaryDto user, UUID fallbackUserId) {
        if (user == null) {
            return new MessageSenderResponse(fallbackUserId, null, null);
        }
        return new MessageSenderResponse(user.id(), user.name(), user.avatarUrl());
    }
}
