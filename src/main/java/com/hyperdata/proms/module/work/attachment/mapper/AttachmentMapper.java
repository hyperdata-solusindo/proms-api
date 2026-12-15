package com.hyperdata.proms.module.work.attachment.mapper;

import com.hyperdata.proms.module.work.attachment.dto.AttachmentItemResponse;
import com.hyperdata.proms.module.work.attachment.entity.TaskAttachment;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AttachmentMapper {

    @Mapping(target = "id", source = "attachment.id")
    @Mapping(target = "uploadedBy", source = "uploadedBy")
    AttachmentItemResponse toItemResponse(TaskAttachment attachment, String downloadUrl, TaskUserDto uploadedBy);
}
