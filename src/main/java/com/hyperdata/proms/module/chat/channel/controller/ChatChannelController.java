package com.hyperdata.proms.module.chat.channel.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.chat.channel.dto.ChannelMemberResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelResponse;
import com.hyperdata.proms.module.chat.channel.dto.CreateChannelRequest;
import com.hyperdata.proms.module.chat.channel.dto.CreateDirectChatRequest;
import com.hyperdata.proms.module.chat.channel.service.ChatChannelService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatChannelController implements ChatChannelApi {

    private final ChatChannelService chatChannelService;

    @Override
    public RestResponse<List<ChannelResponse>> listChannels() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(chatChannelService.listChannels(currentUser.activeTenantId()));
    }

    @Override
    public ResponseEntity<RestResponse<ChannelResponse>> createChannel(
        CreateChannelRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        ChannelResponse created = chatChannelService.createChannel(
            currentUser.activeTenantId(), currentUser.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(RestResponse.ok(created));
    }

    @Override
    public RestResponse<ChannelResponse> getOrCreateDirectChat(CreateDirectChatRequest request) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(chatChannelService.getOrCreateDirectChat(
            currentUser.activeTenantId(), currentUser.userId(), request));
    }

    @Override
    public RestResponse<List<ChannelMemberResponse>> listChannelMembers(UUID channelId) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(
            chatChannelService.listChannelMembers(currentUser.activeTenantId(), channelId));
    }
}
