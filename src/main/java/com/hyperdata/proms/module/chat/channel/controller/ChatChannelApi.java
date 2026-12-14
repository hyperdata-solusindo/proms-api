package com.hyperdata.proms.module.chat.channel.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelMemberResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelResponse;
import com.hyperdata.proms.module.chat.channel.dto.CreateChannelRequest;
import com.hyperdata.proms.module.chat.channel.dto.CreateDirectChatRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(
    name = "Chat Channels",
    description = "Chat channel management, direct messages, and channel membership")
public interface ChatChannelApi {

    @Operation(summary = "List active chat channels in the current workspace")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Channels retrieved successfully"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @GetMapping("/channels")
    RestResponse<List<ChannelResponse>> listChannels();

    @Operation(summary = "Create a new chat channel")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Channel created successfully"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping("/channels")
    ResponseEntity<RestResponse<ChannelResponse>> createChannel(
        @RequestBody
        CreateChannelRequest request);

    @Operation(summary = "Get or create a direct message channel with a target user")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Direct chat retrieved or created"),
        @ApiResponse(responseCode = "400", description = "Validation error"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PostMapping("/direct")
    RestResponse<ChannelResponse> getOrCreateDirectChat(
        @RequestBody
        CreateDirectChatRequest request);

    @Operation(summary = "List active members of a chat channel")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Members retrieved successfully"),
        @ApiResponse(responseCode = "401", description = "Unauthorized"),
        @ApiResponse(responseCode = "404", description = "Channel not found")
    })
    @GetMapping("/channels/{channelId}/members")
    RestResponse<List<ChannelMemberResponse>> listChannelMembers(
        @Parameter(description = "Channel ID") @PathVariable
        UUID channelId);
}
