package com.hyperdata.proms.module.chat.channel.mapper;

import com.hyperdata.proms.module.chat.channel.dto.ChannelMemberResponse;
import com.hyperdata.proms.module.chat.channel.dto.ChannelResponse;
import com.hyperdata.proms.module.chat.channel.entity.ChatChannel;
import com.hyperdata.proms.module.chat.channel.entity.ChatChannelMember;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ChatChannelMapper {

    ChannelResponse toResponse(ChatChannel entity);

    @Mapping(target = "id", source = "member.id")
    @Mapping(target = "channelId", source = "member.channelId")
    @Mapping(target = "userId", source = "member.userId")
    @Mapping(target = "name", source = "profile.name")
    @Mapping(target = "email", source = "profile.email")
    @Mapping(target = "avatarUrl", source = "profile.avatarUrl")
    @Mapping(target = "role", source = "member.role")
    @Mapping(target = "isStarred", source = "member.starred")
    @Mapping(target = "isMuted", source = "member.muted")
    @Mapping(target = "joinedAt", source = "member.joinedAt")
    ChannelMemberResponse toMemberResponse(ChatChannelMember member, WorkspaceMemberDto profile);
}
