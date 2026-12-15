package com.hyperdata.proms.module.work.comment.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import java.util.List;
import java.util.Map;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface CommentMapper {

    ObjectMapper JSON = new ObjectMapper();
    TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };

    @Mapping(target = "id", source = "comment.id")
    @Mapping(target = "body", source = "comment.body", qualifiedByName = "jsonToMap")
    @Mapping(target = "version", source = "comment.updatedAt")
    CommentResponse toResponse(Comment comment, TaskUserDto author, List<TaskUserDto> mentions);

    @Named("mapToJson")
    default String mapToJson(Map<String, Object> value) {
        if (value == null) {
            return null;
        }
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Dokumen komentar tidak dapat diserialisasi", e);
        }
    }

    @Named("jsonToMap")
    default Map<String, Object> jsonToMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return JSON.readValue(json, JSON_OBJECT);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Dokumen komentar korup di database", e);
        }
    }
}
