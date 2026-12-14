package com.hyperdata.proms.module.chat.message.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.chat.message.dto.ChatMessagePageResponse;
import com.hyperdata.proms.module.chat.message.dto.ChatMessageResponse;
import com.hyperdata.proms.module.chat.message.dto.EditMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.ForwardMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.MessageReactionGroupResponse;
import com.hyperdata.proms.module.chat.message.dto.ReactMessageRequest;
import com.hyperdata.proms.module.chat.message.dto.ReactMessageResponse;
import com.hyperdata.proms.module.chat.message.dto.SendMessageRequest;
import com.hyperdata.proms.module.chat.message.service.ChatMessageInteractionService;
import com.hyperdata.proms.module.chat.message.service.ChatMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat Messages", description = "Messaging CRUD & Pinning endpoints")
public class ChatMessageController {

    private final ChatMessageService messageService;
    private final ChatMessageInteractionService interactionService;

    @GetMapping("/channels/{channelId}/messages")
    @Operation(summary = "List messages in a chat channel (cursor-based)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Messages retrieved"),
        @ApiResponse(responseCode = "404", description = "Channel not found or access denied")
    })
    public ResponseEntity<RestResponse<ChatMessagePageResponse>> listMessages(
        @PathVariable
        UUID channelId,
        @RequestParam(required = false)
        UUID before,
        @RequestParam(required = false)
        UUID after,
        @RequestParam(required = false)
        Integer limit) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ChatMessagePageResponse response = messageService.listMessages(
            currentUser.activeTenantId(), currentUser.userId(), channelId, before, after, limit);
        return ResponseEntity.ok(RestResponse.ok(response));
    }

    @PostMapping("/channels/{channelId}/messages")
    @Operation(summary = "Send a message to a chat channel")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Message sent"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "404", description = "Channel or parent message not found")
    })
    public ResponseEntity<RestResponse<ChatMessageResponse>> sendMessage(
        @PathVariable
        UUID channelId, @RequestBody
        SendMessageRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ChatMessageResponse response = messageService.sendMessage(
            currentUser.activeTenantId(), currentUser.userId(), channelId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RestResponse.ok(response));
    }

    @PatchMapping("/messages/{messageId}")
    @Operation(summary = "Edit a chat message (original sender only)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Message updated"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "403", description = "Forbidden: not original sender"),
        @ApiResponse(responseCode = "404", description = "Message not found")
    })
    public ResponseEntity<RestResponse<ChatMessageResponse>> editMessage(
        @PathVariable
        UUID messageId, @RequestBody
        EditMessageRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ChatMessageResponse response = messageService.editMessage(
            currentUser.activeTenantId(), currentUser.userId(), messageId, request);
        return ResponseEntity.ok(RestResponse.ok(response));
    }

    @DeleteMapping("/messages/{messageId}")
    @Operation(summary = "Soft-delete a chat message (original sender only)")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Message deleted"),
        @ApiResponse(responseCode = "403", description = "Forbidden: not original sender"),
        @ApiResponse(responseCode = "404", description = "Message not found")
    })
    public ResponseEntity<RestResponse<Void>> deleteMessage(@PathVariable
    UUID messageId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        messageService.deleteMessage(currentUser.activeTenantId(), currentUser.userId(), messageId);
        return ResponseEntity.ok(RestResponse.ok(null));
    }

    @PostMapping("/messages/{messageId}/pin")
    @Operation(summary = "Toggle pin status on a chat message")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Pin status toggled"),
        @ApiResponse(responseCode = "404", description = "Message not found")
    })
    public ResponseEntity<RestResponse<ChatMessageResponse>> togglePinMessage(
        @PathVariable
        UUID messageId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ChatMessageResponse response = messageService.togglePinMessage(currentUser.activeTenantId(),
            currentUser.userId(),
            messageId);
        return ResponseEntity.ok(RestResponse.ok(response));
    }

    @PostMapping("/messages/{messageId}/forward")
    @Operation(summary = "Forward a chat message to one or more target channels")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Message forwarded"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "404", description = "Message or target channel not found")
    })
    public ResponseEntity<RestResponse<List<ChatMessageResponse>>> forwardMessage(
        @PathVariable
        UUID messageId,
        @RequestBody
        ForwardMessageRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        List<ChatMessageResponse> response = interactionService.forwardMessage(
            currentUser.activeTenantId(), currentUser.userId(), messageId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RestResponse.ok(response));
    }

    @PostMapping("/messages/{messageId}/react")
    @Operation(summary = "Toggle an emoji reaction on a chat message")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Reaction toggled"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "404", description = "Message not found")
    })
    public ResponseEntity<RestResponse<ReactMessageResponse>> toggleReaction(
        @PathVariable
        UUID messageId,
        @RequestBody
        ReactMessageRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ReactMessageResponse response = interactionService.toggleReaction(
            currentUser.activeTenantId(), currentUser.userId(), messageId, request);
        return ResponseEntity.ok(RestResponse.ok(response));
    }

    @GetMapping("/messages/{messageId}/reactions")
    @Operation(summary = "Get grouped emoji reactions and users for a chat message")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Reactions retrieved"),
        @ApiResponse(responseCode = "404", description = "Message not found")
    })
    public ResponseEntity<RestResponse<List<MessageReactionGroupResponse>>> getReactions(
        @PathVariable
        UUID messageId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        List<MessageReactionGroupResponse> response = interactionService.getReactions(
            currentUser.activeTenantId(), currentUser.userId(), messageId);
        return ResponseEntity.ok(RestResponse.ok(response));
    }
}
