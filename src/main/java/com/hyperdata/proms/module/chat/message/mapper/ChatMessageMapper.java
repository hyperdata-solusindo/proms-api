package com.hyperdata.proms.module.chat.message.mapper;

import com.hyperdata.proms.module.chat.message.dto.ChatMessageResponse;
import com.hyperdata.proms.module.chat.message.dto.MessageSenderResponse;
import com.hyperdata.proms.module.chat.message.entity.ChatMessage;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
    componentModel = MappingConstants.ComponentModel.SPRING,
    unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ChatMessageMapper {

    @Mapping(target = "sender", source = "sender")
    @Mapping(target = "id", source = "entity.id")
    @Mapping(target = "channelId", source = "entity.channelId")
    @Mapping(target = "userId", source = "entity.userId")
    @Mapping(target = "parentId", source = "entity.parentId")
    @Mapping(target = "text", source = "entity.text")
    @Mapping(target = "files", source = "entity.files")
    @Mapping(target = "isPinned", source = "entity.pinned")
    @Mapping(target = "pinnedAt", source = "entity.pinnedAt")
    @Mapping(target = "pinnedBy", source = "entity.pinnedBy")
    @Mapping(target = "taskId", source = "entity.taskId")
    @Mapping(target = "editedAt", source = "entity.editedAt")
    @Mapping(target = "createdAt", source = "entity.createdAt")
    @Mapping(target = "updatedAt", source = "entity.updatedAt")
    ChatMessageResponse toResponse(ChatMessage entity, MessageSenderResponse sender);
}
