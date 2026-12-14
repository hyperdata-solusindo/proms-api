package com.hyperdata.proms.module.collaboration.notification.mapper;

import com.hyperdata.proms.module.collaboration.notification.dto.NotificationActorDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationApprovalDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationBoardDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationTaskDto;
import com.hyperdata.proms.module.collaboration.notification.entity.Notification;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface NotificationMapper {

    @Mapping(target = "id", source = "notification.id")
    @Mapping(target = "type", source = "notification.type")
    @Mapping(target = "actor", source = "actor")
    @Mapping(target = "board", source = "board")
    @Mapping(target = "task", source = "task")
    @Mapping(target = "text", source = "text")
    @Mapping(target = "snippet", source = "snippet")
    @Mapping(target = "groupCount", source = "groupCount")
    @Mapping(target = "read", expression = "java(notification.getReadAt() != null)")
    @Mapping(target = "snoozedUntil", source = "notification.snoozedUntil")
    @Mapping(target = "approval", source = "approval")
    @Mapping(target = "createdAt", source = "notification.createdAt")
    NotificationItemResponse toItemResponse(
        Notification notification,
        NotificationActorDto actor,
        NotificationBoardDto board,
        NotificationTaskDto task,
        String text,
        String snippet,
        int groupCount,
        NotificationApprovalDto approval);
}
