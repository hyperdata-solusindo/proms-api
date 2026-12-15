# Komentar Task (`work.comment`: `API-20`, `API-21`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mengimplementasikan fitur komentar task (`API-20` `GET /api/v1/tasks/{taskId}/comments` & `API-21` `POST /api/v1/tasks/{taskId}/comments`) di `com.hyperdata.proms.module.work.comment`, termasuk parser TipTap JSON, isolasi `guest`/`viewer`, aktivitas `commented`, outbox `CommentAdded`, serta integrasi batch `commentCount` pada `TaskService`.

**Architecture:** Modul `work.comment` berada di dalam domain `work`, membaca/menulis entitas `proms.comments`, `proms.comment_mentions`, dan `proms.outbox_events` secara lokal, memakai `BoardClient` & `UserClient` untuk otorisasi dan Golden Stack `Lookups`, serta `TaskRepository`/`TaskActivityRepository` untuk validasi task dan pencatatan aktivitas. `TaskService#toListItems` mengambil jumlah komentar secara batch via `CommentRepository#countActiveGroupedByTaskIds` tanpa circular dependency.

**Tech Stack:** Java 21, Spring Boot 4.1.x, Spring Data JPA, Jackson (`ObjectMapper`), MapStruct, YAVI, JUnit 5 + Mockito + MockMvc (`standaloneSetup`), ArchUnit, Spotless, Maven (`./mvnw`).

**Spec:** [`docs/superpowers/specs/2026-12-15-task-comments-design.md`](../specs/2026-12-15-task-comments-design.md)

**GitHub Issues:** Epic [#19](https://github.com/hyperdata-solusindo/proms-api/issues/19) | Sub-issues [#20](https://github.com/hyperdata-solusindo/proms-api/issues/20), [#21](https://github.com/hyperdata-solusindo/proms-api/issues/21)

## Global Constraints

- **2-Layer Modular Monolith**: Cross-domain calls (`work` -> `identity`) MUST go through `UserClient`. Never import `collaboration.notification` internal classes.
- **DTO Immutability**: Every DTO in `..dto..` MUST be a Java 21 `record`. Never return JPA `@Entity` from Controllers.
- **Entity Rules**: Never use `@Data`; UUID primary keys MUST use `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`.
- **JPA 3-Level Query Rules**: No `OrderBy`, `DeletedAt`, or >1 `And` in derived query names; use Level 2 `@Query` Java Text Blocks and Record DTO projections (`TaskCommentCountDto`).
- **Zero Magic Strings & i18n**: Use `CommentVisibility`, `CommentLimits`, `CommentErrorCode`, `CommentOutboxEventType`, `TaskActivityAction`, `BoardMemberRole`, `BoardStatus`, `CommonErrorCode`, and `Messages.get(...)`.
- **Git Rule**: Never run `git commit` or `git push` automatically. Format code with `./mvnw spotless:apply`.

---

### Task 1: Constants, i18n Messages, Entities, & `TaskCommentCountDto`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/constant/CommentVisibility.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/constant/CommentLimits.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/constant/CommentErrorCode.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/constant/CommentOutboxEventType.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/client/dto/TaskCommentCountDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/entity/Comment.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/entity/CommentMention.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/entity/CommentOutboxEvent.java`
- Create: `src/main/resources/messages/proms/comment.properties`
- Create: `src/main/resources/messages/proms/comment_en.properties`

**Interfaces:**
- Produces: Domain constants, `TaskCommentCountDto(UUID taskId, long count)`, JPA entities `Comment`, `CommentMention`, `CommentOutboxEvent`

- [ ] **Step 1: Create constant classes & i18n bundles**

`CommentVisibility.java`:
```java
package com.hyperdata.proms.module.work.comment.constant;

import java.util.Set;

public final class CommentVisibility {

    public static final String INTERNAL = "internal";
    public static final String CLIENT = "client";
    public static final Set<String> ALL = Set.of(INTERNAL, CLIENT);

    private CommentVisibility() {
    }
}
```

`CommentLimits.java`:
```java
package com.hyperdata.proms.module.work.comment.constant;

public final class CommentLimits {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_BODY_TEXT_LENGTH = 10_000;

    private CommentLimits() {
    }
}
```

`CommentErrorCode.java`:
```java
package com.hyperdata.proms.module.work.comment.constant;

public final class CommentErrorCode {

    public static final String FORBIDDEN_TASK_COMMENT = "FORBIDDEN_TASK_COMMENT";
    public static final String FORBIDDEN_INTERNAL_COMMENT = "FORBIDDEN_INTERNAL_COMMENT";

    private CommentErrorCode() {
    }
}
```

`CommentOutboxEventType.java`:
```java
package com.hyperdata.proms.module.work.comment.constant;

public final class CommentOutboxEventType {

    public static final String COMMENT_ADDED = "CommentAdded";

    private CommentOutboxEventType() {
    }
}
```

`comment.properties`:
```properties
comment.list.retrieved=Berhasil mengambil daftar komentar
comment.created.success=Komentar terkirim
comment.error.forbidden=Anda tidak memiliki hak untuk mengirim komentar pada task ini
comment.error.internal_forbidden=Guest hanya dapat mengirim komentar dengan visibilitas client
comment.error.empty_body=Isi komentar wajib diisi
comment.error.invalid_cursor=Format cursor tidak valid
```

`comment_en.properties`:
```properties
comment.list.retrieved=Comments retrieved successfully
comment.created.success=Comment sent
comment.error.forbidden=You are not allowed to comment on this task
comment.error.internal_forbidden=Guests can only post comments with client visibility
comment.error.empty_body=Comment body is required
comment.error.invalid_cursor=Invalid cursor format
```

- [ ] **Step 2: Create `TaskCommentCountDto.java` and entities (`Comment`, `CommentMention`, `CommentOutboxEvent`)**

`TaskCommentCountDto.java`:
```java
package com.hyperdata.proms.module.work.client.dto;

import java.util.UUID;

public record TaskCommentCountDto(UUID taskId, long count) {
}
```

`Comment.java`:
```java
package com.hyperdata.proms.module.work.comment.entity;

import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "comments", schema = "proms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class Comment {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "task_id", nullable = false)
    private UUID taskId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body", nullable = false, columnDefinition = "jsonb")
    private String body;

    @Column(name = "body_text", nullable = false)
    private String bodyText = "";

    @Column(name = "visibility", nullable = false)
    private String visibility = CommentVisibility.INTERNAL;

    @Column(name = "edited_at")
    private Instant editedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Generated(event = EventType.UPDATE)
    @Column(name = "updated_at", nullable = false, updatable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.bodyText == null) {
            this.bodyText = "";
        }
        if (this.visibility == null) {
            this.visibility = CommentVisibility.INTERNAL;
        }
    }
}
```

`CommentMention.java`:
```java
package com.hyperdata.proms.module.work.comment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "comment_mentions", schema = "proms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class CommentMention {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "comment_id", nullable = false)
    private UUID commentId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "referenced_task")
    private UUID referencedTask;
}
```

`CommentOutboxEvent.java`:
```java
package com.hyperdata.proms.module.work.comment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_events", schema = "proms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class CommentOutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload = "{}";

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @PrePersist
    protected void onCreate() {
        if (this.occurredAt == null) {
            this.occurredAt = Instant.now();
        }
        if (this.payload == null) {
            this.payload = "{}";
        }
    }
}
```

- [ ] **Step 3: Verify compilation & ArchitectureTest**

Run: `rtk ./mvnw test -Dtest="ArchitectureTest"`
Expected: PASS.

---

### Task 2: Repositories, DTOs, & `CommentMapper`

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/repository/CommentRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/repository/CommentMentionRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/repository/CommentOutboxRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/dto/CommentResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/dto/CommentCursorResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/dto/CreateCommentRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/mapper/CommentMapper.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/comment/dto/CreateCommentRequestValidationTest.java`

- [ ] **Step 1: Write failing DTO validation tests**

```java
package com.hyperdata.proms.module.work.comment.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CreateCommentRequestValidationTest {

    @Test
    @DisplayName("GIVEN null or empty body WHEN validating CreateCommentRequest THEN returns violation")
    void givenNullOrEmptyBody_whenValidating_thenReturnsViolation() {
        assertThat(CreateCommentRequest.validator.validate(new CreateCommentRequest(null, "internal")).isValid())
            .isFalse();
        assertThat(CreateCommentRequest.validator.validate(new CreateCommentRequest(Map.of(), "internal")).isValid())
            .isFalse();
    }

    @Test
    @DisplayName("GIVEN invalid visibility WHEN validating CreateCommentRequest THEN returns violation")
    void givenInvalidVisibility_whenValidating_thenReturnsViolation() {
        CreateCommentRequest req = new CreateCommentRequest(Map.of("type", "doc"), "public");
        assertThat(CreateCommentRequest.validator.validate(req).isValid()).isFalse();
    }

    @Test
    @DisplayName("GIVEN valid body and null visibility WHEN validating CreateCommentRequest THEN returns valid")
    void givenValidBody_whenValidating_thenReturnsValid() {
        CreateCommentRequest req = new CreateCommentRequest(Map.of("type", "doc"), null);
        assertThat(CreateCommentRequest.validator.validate(req).isValid()).isTrue();
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="CreateCommentRequestValidationTest"`
Expected: FAIL.

- [ ] **Step 3: Create Repositories, DTOs, and `CommentMapper`**

`CommentRepository.java`:
```java
package com.hyperdata.proms.module.work.comment.repository;

import com.hyperdata.proms.module.work.client.dto.TaskCommentCountDto;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @Query("""
            SELECT c FROM Comment c
            WHERE c.taskId = :taskId
              AND c.deletedAt IS NULL
              AND (:guestOnly = false OR c.visibility = :clientVisibility)
            ORDER BY c.createdAt DESC, c.id DESC
        """)
    List<Comment> findLatestVisibleByTaskId(
        @Param("taskId")
        UUID taskId,
        @Param("guestOnly")
        boolean guestOnly,
        @Param("clientVisibility")
        String clientVisibility,
        Limit limit);

    @Query("""
            SELECT c FROM Comment c
            WHERE c.taskId = :taskId
              AND c.deletedAt IS NULL
              AND (:guestOnly = false OR c.visibility = :clientVisibility)
              AND (c.createdAt < :cursorCreatedAt
                   OR (c.createdAt = :cursorCreatedAt AND c.id < :cursorId))
            ORDER BY c.createdAt DESC, c.id DESC
        """)
    List<Comment> findOlderVisibleByTaskId(
        @Param("taskId")
        UUID taskId,
        @Param("guestOnly")
        boolean guestOnly,
        @Param("clientVisibility")
        String clientVisibility,
        @Param("cursorCreatedAt")
        Instant cursorCreatedAt,
        @Param("cursorId")
        UUID cursorId,
        Limit limit);

    @Query("""
            SELECT new com.hyperdata.proms.module.work.client.dto.TaskCommentCountDto(c.taskId, COUNT(c.id))
            FROM Comment c
            WHERE c.taskId IN :taskIds
              AND c.deletedAt IS NULL
            GROUP BY c.taskId
        """)
    List<TaskCommentCountDto> countActiveGroupedByTaskIds(@Param("taskIds")
    Collection<UUID> taskIds);
}
```

`CommentMentionRepository.java`:
```java
package com.hyperdata.proms.module.work.comment.repository;

import com.hyperdata.proms.module.work.comment.entity.CommentMention;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CommentMentionRepository extends JpaRepository<CommentMention, UUID> {

    @Query("""
            SELECT m FROM CommentMention m
            WHERE m.commentId IN :commentIds
        """)
    List<CommentMention> findByCommentIds(@Param("commentIds")
    Collection<UUID> commentIds);
}
```

`CommentOutboxRepository.java`:
```java
package com.hyperdata.proms.module.work.comment.repository;

import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentOutboxRepository extends JpaRepository<CommentOutboxEvent, Long> {
}
```

`CommentCursorResponse.java`:
```java
package com.hyperdata.proms.module.work.comment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Satu halaman komentar dengan cursor halaman berikutnya")
public record CommentCursorResponse<T>(
    @Schema(description = "Daftar komentar pada halaman ini")
    List<T> items,
    @Schema(description = "Cursor halaman berikutnya; null bila halaman terakhir", example = "MTczMjA3NTIwMDAwMHwwMTkz...")
    String nextCursor) {

    @Schema(description = "Metadata paging cursor")
    public record Meta(
        @Schema(description = "Cursor halaman berikutnya; null bila halaman terakhir")
        String nextCursor) {
    }

    public Meta meta() {
        return new Meta(nextCursor);
    }
}
```

`CommentResponse.java`:
```java
package com.hyperdata.proms.module.work.comment.dto;

import com.hyperdata.proms.common.docs.annotation.VersionEpochSchema;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Representasi komentar task")
public record CommentResponse(
    @Schema(description = "UUID komentar")
    UUID id,
    @Schema(description = "UUID task")
    UUID taskId,
    @Schema(description = "Penulis komentar")
    TaskUserDto author,
    @Schema(description = "Dokumen editor TipTap/ProseMirror JSON")
    Map<String, Object> body,
    @Schema(description = "Representasi teks polos hasil ekstraksi server", example = "@Fariz siap, aku cek sore ini")
    String bodyText,
    @Schema(
        description = "Visibilitas komentar",
        example = CommentVisibility.INTERNAL,
        allowableValues = {CommentVisibility.INTERNAL, CommentVisibility.CLIENT})
    String visibility,
    @Schema(description = "Daftar user yang di-mention dalam komentar")
    List<TaskUserDto> mentions,
    @Schema(description = "Waktu terakhir diedit", format = "date-time")
    Instant editedAt,
    @Schema(description = "Waktu dibuat", format = "date-time")
    Instant createdAt,
    @VersionEpochSchema
    Instant version) {
}
```

`CreateCommentRequest.java`:
```java
package com.hyperdata.proms.module.work.comment.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import am.ik.yavi.core.ViolationMessage;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "Payload pengiriman komentar baru (API-21)")
public record CreateCommentRequest(
    @Schema(description = "Dokumen editor TipTap/ProseMirror JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    Map<String, Object> body,

    @Schema(
        description = "Visibilitas komentar (internal atau client; default internal untuk member, client untuk guest)",
        example = CommentVisibility.INTERNAL,
        allowableValues = {CommentVisibility.INTERNAL, CommentVisibility.CLIENT})
    String visibility) {

    public static final Validator<CreateCommentRequest> validator = ValidatorBuilder.<CreateCommentRequest>of()
        .constraintOnObject(CreateCommentRequest::body, "body", c -> c
            .notNull()
            .message("Isi komentar wajib diisi")
            .predicate(
                b -> b == null || !b.isEmpty(),
                ViolationMessage.of("body.empty", "Isi komentar tidak boleh kosong")))
        .constraint(CreateCommentRequest::visibility, "visibility", c -> c
            .predicate(
                v -> v == null || CommentVisibility.ALL.contains(v),
                ViolationMessage.of(
                    "visibility.invalid",
                    "Visibility tidak valid. Pilihan: " + String.join(", ", CommentVisibility.ALL))))
        .build();
}
```

`CommentMapper.java`:
```java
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
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="CreateCommentRequestValidationTest,ArchitectureTest"`
Expected: PASS.

---

### Task 3: `TipTapContentExtractor` & Unit Tests

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/service/TipTapContentExtractor.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/comment/service/TipTapContentExtractorTest.java`

- [ ] **Step 1: Write failing tests in `TipTapContentExtractorTest.java`**

```java
package com.hyperdata.proms.module.work.comment.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TipTapContentExtractorTest {

    @Test
    @DisplayName("GIVEN TipTap doc with mention, text, and #NB-12 ref WHEN extract THEN extracts bodyText, userIds, and taskKeys")
    void givenTipTapDoc_whenExtract_thenExtractsTextMentionsAndTaskKeys() {
        UUID mentionedId = UUID.randomUUID();
        Map<String, Object> doc = Map.of(
            "type", "doc",
            "content", List.of(
                Map.of(
                    "type", "paragraph",
                    "content", List.of(
                        Map.of("type", "mention", "attrs", Map.of("id", mentionedId.toString(), "label", "Fariz Keren")),
                        Map.of("type", "text", "text", " tolong cek #NB-12 sore ini")))));

        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(doc);

        assertThat(extracted.bodyText()).isEqualTo("@Fariz Keren tolong cek #NB-12 sore ini");
        assertThat(extracted.mentionUserIds()).containsExactly(mentionedId);
        assertThat(extracted.taskReferences())
            .containsExactly(new TipTapContentExtractor.TaskReferenceToken("NB", 12));
    }

    @Test
    @DisplayName("GIVEN empty TipTap doc WHEN extract THEN returns blank bodyText and empty collections")
    void givenEmptyDoc_whenExtract_thenReturnsBlankBodyText() {
        Map<String, Object> doc = Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph")));
        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(doc);

        assertThat(extracted.bodyText()).isBlank();
        assertThat(extracted.mentionUserIds()).isEmpty();
        assertThat(extracted.taskReferences()).isEmpty();
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="TipTapContentExtractorTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `TipTapContentExtractor.java`**

```java
package com.hyperdata.proms.module.work.comment.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TipTapContentExtractor {

    private static final String NODE_TYPE = "type";
    private static final String NODE_CONTENT = "content";
    private static final String NODE_ATTRS = "attrs";
    private static final String NODE_TEXT = "text";
    private static final String TYPE_MENTION = "mention";
    private static final String TYPE_TEXT = "text";
    private static final String TYPE_HARD_BREAK = "hardBreak";
    private static final Set<String> BLOCK_TYPES = Set.of(
        "paragraph", "heading", "blockquote", "codeBlock", "listItem");
    private static final Pattern TASK_REF_PATTERN = Pattern.compile("#([A-Z]{2,5})-(\\d+)");

    private TipTapContentExtractor() {
    }

    record TaskReferenceToken(String boardKey, int number) {
    }

    record ExtractedContent(
        String bodyText,
        Set<UUID> mentionUserIds,
        Set<TaskReferenceToken> taskReferences) {
    }

    static ExtractedContent extract(Map<String, Object> document) {
        StringBuilder text = new StringBuilder();
        Set<UUID> userIds = new LinkedHashSet<>();
        Set<TaskReferenceToken> taskRefs = new LinkedHashSet<>();

        if (document != null) {
            visitNode(document, text, userIds, taskRefs);
        }

        return new ExtractedContent(
            text.toString().trim(),
            Set.copyOf(userIds),
            Set.copyOf(taskRefs));
    }

    private static void visitNode(
        Map<?, ?> node,
        StringBuilder text,
        Set<UUID> userIds,
        Set<TaskReferenceToken> taskRefs) {
        Object typeObj = node.get(NODE_TYPE);
        String type = typeObj != null ? typeObj.toString() : "";

        if (TYPE_TEXT.equals(type)) {
            Object rawText = node.get(NODE_TEXT);
            if (rawText != null) {
                String value = rawText.toString();
                text.append(value);
                Matcher matcher = TASK_REF_PATTERN.matcher(value);
                while (matcher.find()) {
                    taskRefs.add(new TaskReferenceToken(matcher.group(1), Integer.parseInt(matcher.group(2))));
                }
            }
            return;
        }

        if (TYPE_MENTION.equals(type)) {
            Object attrsObj = node.get(NODE_ATTRS);
            if (attrsObj instanceof Map<?, ?> attrs) {
                Object idObj = attrs.get("id");
                if (idObj != null) {
                    try {
                        userIds.add(UUID.fromString(idObj.toString().trim()));
                    } catch (IllegalArgumentException ignored) {
                        // abaikan id mention tidak valid
                    }
                }
                Object labelObj = attrs.get("label");
                if (labelObj != null && !labelObj.toString().isBlank()) {
                    text.append('@').append(labelObj.toString().trim());
                }
            }
            return;
        }

        if (TYPE_HARD_BREAK.equals(type)) {
            text.append('\n');
            return;
        }

        Object contentObj = node.get(NODE_CONTENT);
        if (contentObj instanceof List<?> children) {
            for (Object child : children) {
                if (child instanceof Map<?, ?> childMap) {
                    visitNode(childMap, text, userIds, taskRefs);
                }
            }
        }

        if (BLOCK_TYPES.contains(type) && !text.isEmpty() && text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        }
    }
}
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="TipTapContentExtractorTest"`
Expected: PASS.

---

### Task 4: `CommentService` (`API-20` & `API-21`) + Unit Tests

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/service/CommentService.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/comment/service/CommentServiceTest.java`

- [ ] **Step 1: Write failing tests in `CommentServiceTest.java`**

Cover:
- `listComments`: member retrieves all visibilities with mentions & author enriched via `UserClient`; guest only receives `client` visibility; guest on non-`sharedWithClient` task throws `404 TASK_NOT_FOUND`; malformed cursor throws `422`.
- `createComment`: member saves `Comment`, `CommentMention` (valid user mention + `#NB-12` task ref), `TaskActivities` (`commented`), and `CommentOutboxEvent` (`CommentAdded`); guest defaults to `client` and rejects `internal` (`403 FORBIDDEN_INTERNAL_COMMENT`); viewer throws `403 FORBIDDEN_TASK_COMMENT`; archived board throws `409 BOARD_ARCHIVED`; blank extracted text throws `422`.

```java
package com.hyperdata.proms.module.work.comment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.comment.constant.CommentErrorCode;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import com.hyperdata.proms.module.work.comment.entity.CommentMention;
import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import com.hyperdata.proms.module.work.comment.mapper.CommentMapper;
import com.hyperdata.proms.module.work.comment.repository.CommentMentionRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentOutboxRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentRepository;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

@ExtendWith(MockitoExtension.class)
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CommentMentionRepository commentMentionRepository;
    @Mock
    private CommentOutboxRepository commentOutboxRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskActivityRepository taskActivityRepository;
    @Mock
    private BoardClient boardClient;
    @Mock
    private UserClient userClient;
    @Mock
    private EntityManager entityManager;

    private final CommentMapper commentMapper = Mappers.getMapper(CommentMapper.class);
    private CommentService commentService;

    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        commentService = new CommentService(
            commentRepository,
            commentMentionRepository,
            commentOutboxRepository,
            taskRepository,
            taskActivityRepository,
            commentMapper,
            boardClient,
            userClient,
            entityManager);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "user@proms.co.id", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("GIVEN guest on shared task WHEN listComments THEN queries client visibility only")
    void givenGuestOnSharedTask_whenListComments_thenFiltersClientVisibility() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();

        Task task = activeTask(taskId, boardId, true);
        Comment comment = new Comment();
        comment.setId(commentId);
        comment.setTenantId(tenantId);
        comment.setTaskId(taskId);
        comment.setAuthorId(userId);
        comment.setBody("{\"type\":\"doc\"}");
        comment.setBodyText("Halo klien");
        comment.setVisibility(CommentVisibility.CLIENT);
        comment.setCreatedAt(Instant.now());
        comment.setUpdatedAt(Instant.now());

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(task));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));
        given(commentRepository.findLatestVisibleByTaskId(eq(taskId), eq(true), eq(CommentVisibility.CLIENT), any(Limit.class)))
            .willReturn(List.of(comment));
        given(commentMentionRepository.findByCommentIds(Set.of(commentId))).willReturn(List.of());
        given(userClient.findSummariesByIds(Set.of(userId)))
            .willReturn(List.of(new UserSummaryDto(userId, "Guest User", "guest@proms.co.id", null)));

        CommentCursorResponse<CommentResponse> result = commentService.listComments(taskId, currentUser, null, 20);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().visibility()).isEqualTo(CommentVisibility.CLIENT);
    }

    @Test
    @DisplayName("GIVEN viewer WHEN createComment THEN throws FORBIDDEN_TASK_COMMENT")
    void givenViewer_whenCreateComment_thenThrowsForbidden() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph",
                "content", List.of(Map.of("type", "text", "text", "Hai"))))),
            CommentVisibility.INTERNAL);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.VIEWER, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> commentService.createComment(taskId, currentUser, req))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(CommentErrorCode.FORBIDDEN_TASK_COMMENT));
    }

    @Test
    @DisplayName("GIVEN guest sending internal visibility WHEN createComment THEN throws FORBIDDEN_INTERNAL_COMMENT")
    void givenGuestSendingInternal_whenCreateComment_thenThrowsForbiddenInternal() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph",
                "content", List.of(Map.of("type", "text", "text", "Hai"))))),
            CommentVisibility.INTERNAL);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, true)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.GUEST, false, BoardStatus.ACTIVE)));

        assertThatThrownBy(() -> commentService.createComment(taskId, currentUser, req))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(CommentErrorCode.FORBIDDEN_INTERNAL_COMMENT));
    }

    @Test
    @DisplayName("GIVEN valid member comment with mention and #NB-12 WHEN createComment THEN saves comment, mentions, activity, and outbox")
    void givenValidCommentWithMentionAndRef_whenCreateComment_thenPersistsAll() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();
        UUID mentionedUserId = UUID.randomUUID();
        UUID refTaskId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();

        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of(Map.of("type", "paragraph", "content", List.of(
                Map.of("type", "mention", "attrs", Map.of("id", mentionedUserId.toString(), "label", "Fariz")),
                Map.of("type", "text", "text", " cek #NB-12"))))),
            null);

        Task refTask = activeTask(refTaskId, boardId, false);
        refTask.setNumber(12);

        given(taskRepository.findActiveById(taskId)).willReturn(Optional.of(activeTask(taskId, boardId, false)));
        given(boardClient.getPermission(boardId, userId)).willReturn(Optional.of(
            new BoardPermissionDto(boardId, userId, BoardMemberRole.MEMBER, false, BoardStatus.ACTIVE)));
        given(boardClient.findMemberUserIds(boardId)).willReturn(Set.of(userId, mentionedUserId));
        given(taskRepository.findActiveByNumber(12)).willReturn(List.of(refTask));
        given(boardClient.findByIds(Set.of(boardId)))
            .willReturn(List.of(new BoardSummaryDto(boardId, "NB", "Nusa Bioscience", BoardStatus.ACTIVE)));
        given(commentRepository.saveAndFlush(any(Comment.class))).willAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setId(commentId);
            c.setCreatedAt(Instant.now());
            c.setUpdatedAt(Instant.now());
            return c;
        });
        given(userClient.findSummariesByIds(Set.of(userId, mentionedUserId))).willReturn(List.of(
            new UserSummaryDto(userId, "Rina A", "rina@proms.co.id", null),
            new UserSummaryDto(mentionedUserId, "Fariz", "fariz@proms.co.id", null)));

        CommentResponse response = commentService.createComment(taskId, currentUser, req);

        assertThat(response.id()).isEqualTo(commentId);
        assertThat(response.visibility()).isEqualTo(CommentVisibility.INTERNAL);
        assertThat(response.bodyText()).isEqualTo("@Fariz cek #NB-12");
        assertThat(response.mentions()).hasSize(1);
        verify(commentMentionRepository).saveAll(anyCollection());
        verify(taskActivityRepository).save(any());
        ArgumentCaptor<CommentOutboxEvent> outboxCaptor = ArgumentCaptor.forClass(CommentOutboxEvent.class);
        verify(commentOutboxRepository).save(outboxCaptor.capture());
        assertThat(outboxCaptor.getValue().getEventType()).isEqualTo("CommentAdded");
    }

    private Task activeTask(UUID taskId, UUID boardId, boolean sharedWithClient) {
        Task task = new Task();
        task.setId(taskId);
        task.setTenantId(tenantId);
        task.setBoardId(boardId);
        task.setSharedWithClient(sharedWithClient);
        return task;
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="CommentServiceTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `CommentService.java`**

```java
package com.hyperdata.proms.module.work.comment.service;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.identity.client.contract.UserClient;
import com.hyperdata.proms.module.identity.client.dto.UserSummaryDto;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentErrorCode;
import com.hyperdata.proms.module.work.comment.constant.CommentLimits;
import com.hyperdata.proms.module.work.comment.constant.CommentOutboxEventType;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.entity.Comment;
import com.hyperdata.proms.module.work.comment.entity.CommentMention;
import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import com.hyperdata.proms.module.work.comment.mapper.CommentMapper;
import com.hyperdata.proms.module.work.comment.repository.CommentMentionRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentOutboxRepository;
import com.hyperdata.proms.module.work.comment.repository.CommentRepository;
import com.hyperdata.proms.module.work.task.constant.TaskActivityAction;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.entity.TaskActivities;
import com.hyperdata.proms.module.work.task.repository.TaskActivityRepository;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@TenantScoped
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentService {

    private static final int INITIALS_SINGLE_WORD_LENGTH = 2;

    private final CommentRepository commentRepository;
    private final CommentMentionRepository commentMentionRepository;
    private final CommentOutboxRepository commentOutboxRepository;
    private final TaskRepository taskRepository;
    private final TaskActivityRepository taskActivityRepository;
    private final CommentMapper commentMapper;
    private final BoardClient boardClient;
    private final UserClient userClient;
    private final EntityManager entityManager;

    public CommentCursorResponse<CommentResponse> listComments(
        UUID taskId,
        CurrentUser currentUser,
        String cursor,
        Integer limit) {
        Task task = findActiveTask(taskId);
        BoardPermissionDto permission = resolveReadPermission(task, currentUser.userId());
        boolean guestOnly = !permission.isOwner() && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role());

        int size = resolveLimit(limit);
        Limit fetchLimit = Limit.of(size + 1);
        DecodedCursor decodedCursor = decodeCursor(cursor);

        List<Comment> rows = decodedCursor == null
            ? commentRepository.findLatestVisibleByTaskId(taskId, guestOnly, CommentVisibility.CLIENT, fetchLimit)
            : commentRepository.findOlderVisibleByTaskId(
                taskId, guestOnly, CommentVisibility.CLIENT, decodedCursor.createdAt(), decodedCursor.id(), fetchLimit);

        boolean hasMore = rows.size() > size;
        List<Comment> pageRows = hasMore ? rows.subList(0, size) : rows;
        if (pageRows.isEmpty()) {
            return new CommentCursorResponse<>(List.of(), null);
        }

        Set<UUID> commentIds = Lookups.extractIds(pageRows, Comment::getId);
        List<CommentMention> mentions = commentMentionRepository.findByCommentIds(commentIds);
        Map<UUID, List<UUID>> mentionUserIdsByComment = Lookups.groupingBy(
            mentions.stream().filter(m -> m.getUserId() != null).toList(),
            CommentMention::getCommentId,
            CommentMention::getUserId);

        Set<UUID> userIds = new LinkedHashSet<>();
        pageRows.forEach(c -> userIds.add(c.getAuthorId()));
        mentions.stream().map(CommentMention::getUserId).filter(Objects::nonNull).forEach(userIds::add);
        Map<UUID, TaskUserDto> users = loadUsers(userIds);

        List<CommentResponse> items = pageRows.stream().map(comment -> {
            List<TaskUserDto> mentionUsers = mentionUserIdsByComment
                .getOrDefault(comment.getId(), List.of())
                .stream()
                .map(users::get)
                .filter(Objects::nonNull)
                .toList();
            return commentMapper.toResponse(comment, users.get(comment.getAuthorId()), mentionUsers);
        }).toList();

        Comment last = pageRows.getLast();
        String nextCursor = hasMore ? encodeCursor(last.getCreatedAt(), last.getId()) : null;
        return new CommentCursorResponse<>(items, nextCursor);
    }

    @Transactional
    public CommentResponse createComment(UUID taskId, CurrentUser currentUser, CreateCommentRequest request) {
        UUID userId = currentUser.userId();
        UUID tenantId = currentUser.activeTenantId();
        Task task = findActiveTask(taskId);
        BoardPermissionDto permission = resolveReadPermission(task, userId);

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(permission.boardStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("task.error.board_archived"),
                HttpStatus.CONFLICT);
        }

        String effectiveVisibility = resolveWriteVisibility(permission, request.visibility());
        TipTapContentExtractor.ExtractedContent extracted = TipTapContentExtractor.extract(request.body());
        if (extracted.bodyText().isBlank() || extracted.bodyText().length() > CommentLimits.MAX_BODY_TEXT_LENGTH) {
            throw new BusinessException(
                CommonErrorCode.VALIDATION,
                Messages.get("comment.error.empty_body"));
        }

        Comment comment = new Comment();
        comment.setTenantId(tenantId);
        comment.setTaskId(taskId);
        comment.setAuthorId(userId);
        comment.setBody(commentMapper.mapToJson(request.body()));
        comment.setBodyText(extracted.bodyText());
        comment.setVisibility(effectiveVisibility);

        comment = commentRepository.saveAndFlush(comment);
        entityManager.refresh(comment);

        Set<UUID> validMentionUserIds = filterBoardMembers(task.getBoardId(), extracted.mentionUserIds());
        Set<UUID> referencedTaskIds = resolveReferencedTasks(extracted.taskReferences());

        List<CommentMention> mentionEntities = new ArrayList<>();
        for (UUID mentionUserId : validMentionUserIds) {
            CommentMention mention = new CommentMention();
            mention.setTenantId(tenantId);
            mention.setCommentId(comment.getId());
            mention.setUserId(mentionUserId);
            mentionEntities.add(mention);
        }
        for (UUID refTaskId : referencedTaskIds) {
            CommentMention mention = new CommentMention();
            mention.setTenantId(tenantId);
            mention.setCommentId(comment.getId());
            mention.setReferencedTask(refTaskId);
            mentionEntities.add(mention);
        }
        if (!mentionEntities.isEmpty()) {
            commentMentionRepository.saveAll(mentionEntities);
        }

        TaskActivities activity = new TaskActivities();
        activity.setTenantId(tenantId);
        activity.setTaskId(taskId);
        activity.setActorId(userId);
        activity.setAction(TaskActivityAction.COMMENTED);
        taskActivityRepository.save(activity);

        Map<String, Object> outboxPayload = new LinkedHashMap<>();
        outboxPayload.put("commentId", comment.getId().toString());
        outboxPayload.put("taskId", taskId.toString());
        outboxPayload.put("boardId", task.getBoardId().toString());
        outboxPayload.put("visibility", effectiveVisibility);
        outboxPayload.put("mentionUserIds", validMentionUserIds.stream().map(UUID::toString).toList());

        CommentOutboxEvent outboxEvent = new CommentOutboxEvent();
        outboxEvent.setTenantId(tenantId);
        outboxEvent.setEventType(CommentOutboxEventType.COMMENT_ADDED);
        outboxEvent.setAggregateId(comment.getId());
        outboxEvent.setPayload(commentMapper.mapToJson(outboxPayload));
        outboxEvent.setActorId(userId);
        commentOutboxRepository.save(outboxEvent);

        Set<UUID> userIds = new LinkedHashSet<>(validMentionUserIds);
        userIds.add(userId);
        Map<UUID, TaskUserDto> users = loadUsers(userIds);
        List<TaskUserDto> mentionUsers = validMentionUserIds.stream()
            .map(users::get)
            .filter(Objects::nonNull)
            .toList();

        return commentMapper.toResponse(comment, users.get(userId), mentionUsers);
    }

    private Task findActiveTask(UUID taskId) {
        return taskRepository.findActiveById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
    }

    private BoardPermissionDto resolveReadPermission(Task task, UUID userId) {
        BoardPermissionDto permission = boardClient.getPermission(task.getBoardId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found")));
        if (!permission.isOwner()
            && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())
            && !task.isSharedWithClient()) {
            throw new ResourceNotFoundException(
                CommonErrorCode.TASK_NOT_FOUND,
                Messages.get("task.error.not_found"));
        }
        return permission;
    }

    private static String resolveWriteVisibility(BoardPermissionDto permission, String requestedVisibility) {
        if (!permission.isOwner() && BoardMemberRole.VIEWER.equalsIgnoreCase(permission.role())) {
            throw new BusinessException(
                CommentErrorCode.FORBIDDEN_TASK_COMMENT,
                Messages.get("comment.error.forbidden"),
                HttpStatus.FORBIDDEN);
        }
        if (!permission.isOwner() && BoardMemberRole.GUEST.equalsIgnoreCase(permission.role())) {
            if (requestedVisibility != null && !CommentVisibility.CLIENT.equals(requestedVisibility)) {
                throw new BusinessException(
                    CommentErrorCode.FORBIDDEN_INTERNAL_COMMENT,
                    Messages.get("comment.error.internal_forbidden"),
                    HttpStatus.FORBIDDEN);
            }
            return CommentVisibility.CLIENT;
        }
        return requestedVisibility != null ? requestedVisibility : CommentVisibility.INTERNAL;
    }

    private Set<UUID> filterBoardMembers(UUID boardId, Set<UUID> candidateUserIds) {
        if (candidateUserIds.isEmpty()) {
            return Set.of();
        }
        Set<UUID> boardMembers = boardClient.findMemberUserIds(boardId);
        Set<UUID> filtered = new LinkedHashSet<>();
        for (UUID candidate : candidateUserIds) {
            if (boardMembers.contains(candidate)) {
                filtered.add(candidate);
            }
        }
        return filtered;
    }

    private Set<UUID> resolveReferencedTasks(Set<TipTapContentExtractor.TaskReferenceToken> tokens) {
        if (tokens.isEmpty()) {
            return Set.of();
        }
        Set<Integer> numbers = new LinkedHashSet<>();
        tokens.forEach(t -> numbers.add(t.number()));
        List<Task> candidates = new ArrayList<>();
        for (Integer number : numbers) {
            candidates.addAll(taskRepository.findActiveByNumber(number));
        }
        if (candidates.isEmpty()) {
            return Set.of();
        }
        Set<UUID> boardIds = Lookups.extractIds(candidates, Task::getBoardId);
        Map<UUID, String> boardKeys = Lookups.toMap(
            boardClient.findByIds(boardIds),
            BoardSummaryDto::id,
            BoardSummaryDto::key);

        Set<UUID> resolved = new LinkedHashSet<>();
        for (Task candidate : candidates) {
            String key = boardKeys.get(candidate.getBoardId());
            if (key != null && candidate.getNumber() != null
                && tokens.contains(new TipTapContentExtractor.TaskReferenceToken(key, candidate.getNumber()))) {
                resolved.add(candidate.getId());
            }
        }
        return resolved;
    }

    private Map<UUID, TaskUserDto> loadUsers(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            userClient.findSummariesByIds(userIds),
            UserSummaryDto::id,
            u -> new TaskUserDto(u.id(), u.name(), initials(u.name()), u.avatarUrl()));
    }

    private static int resolveLimit(Integer limit) {
        if (limit == null) {
            return CommentLimits.DEFAULT_PAGE_SIZE;
        }
        return Math.clamp(limit, 1, CommentLimits.MAX_PAGE_SIZE);
    }

    private record DecodedCursor(Instant createdAt, UUID id) {
    }

    private static DecodedCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Malformed cursor");
            }
            return new DecodedCursor(Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CommonErrorCode.VALIDATION, Messages.get("comment.error.invalid_cursor"));
        }
    }

    private static String encodeCursor(Instant createdAt, UUID id) {
        String raw = createdAt.toEpochMilli() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(INITIALS_SINGLE_WORD_LENGTH, parts[0].length()))
                .toUpperCase(Locale.ROOT);
        }
        return (parts[0].substring(0, 1) + parts[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }
}
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="CommentServiceTest"`
Expected: PASS.

---

### Task 5: `CommentApi`, `CommentController` (`API-20`, `API-21`), & Controller Tests

**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/controller/CommentApi.java`
- Create: `src/main/java/com/hyperdata/proms/module/work/comment/controller/CommentController.java`
- Create: `src/test/java/com/hyperdata/proms/module/work/comment/controller/CommentControllerTest.java`

- [ ] **Step 1: Write failing tests in `CommentControllerTest.java`**

```java
package com.hyperdata.proms.module.work.comment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.service.CommentService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class CommentControllerTest {

    @Mock
    private CommentService commentService;

    @InjectMocks
    private CommentController controller;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/tasks/{taskId}/comments THEN returns 200")
    void givenAuthenticatedUser_whenListComments_thenReturns200() throws Exception {
        UUID taskId = UUID.randomUUID();
        CommentResponse item = new CommentResponse(
            UUID.randomUUID(), taskId,
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null),
            Map.of("type", "doc"), "Halo", CommentVisibility.INTERNAL,
            List.of(), null, Instant.now(), Instant.now());

        given(commentService.listComments(eq(taskId), eq(currentUser), any(), any()))
            .willReturn(new CommentCursorResponse<>(List.of(item), null));

        mockMvc.perform(get("/api/v1/tasks/{taskId}/comments", taskId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].bodyText").value("Halo"));
    }

    @Test
    @DisplayName("GIVEN valid comment payload WHEN POST /api/v1/tasks/{taskId}/comments THEN returns 201 Created")
    void givenValidPayload_whenCreateComment_thenReturns201() throws Exception {
        UUID taskId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of()), CommentVisibility.INTERNAL);
        CommentResponse res = new CommentResponse(
            UUID.randomUUID(), taskId,
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null),
            req.body(), "Siap", CommentVisibility.INTERNAL,
            List.of(), null, Instant.now(), Instant.now());

        given(commentService.createComment(eq(taskId), eq(currentUser), any())).willReturn(res);

        mockMvc.perform(post("/api/v1/tasks/{taskId}/comments", taskId)
            .header("Idempotency-Key", "7f3c2a1e-mob-0001")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(201))
            .andExpect(jsonPath("$.data.bodyText").value("Siap"));
    }

    @Test
    @DisplayName("GIVEN empty body WHEN POST /api/v1/tasks/{taskId}/comments THEN returns 422 VALIDATION")
    void givenEmptyBody_whenCreateComment_thenReturns422() throws Exception {
        UUID taskId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(Map.of(), CommentVisibility.INTERNAL);

        mockMvc.perform(post("/api/v1/tasks/{taskId}/comments", taskId)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("VALIDATION"));
    }
}
```

- [ ] **Step 2: Run test to verify failure**

Run: `rtk ./mvnw test -Dtest="CommentControllerTest"`
Expected: FAIL.

- [ ] **Step 3: Create `CommentApi.java` & `CommentController.java`**

`CommentApi.java`:
```java
package com.hyperdata.proms.module.work.comment.controller;

import com.hyperdata.proms.common.docs.annotation.ApiResponseNotFound;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

@Tag(name = "Tasks", description = "Task saya, detail task, pembaruan, pemindahan kolom, komentar, dan riwayat aktivitas")
@RequestMapping("/api/v1/tasks/{taskId}/comments")
public interface CommentApi {

    @Operation(
        summary = "Daftar Komentar Task",
        description = "API-20. Mengambil komentar task terbaru dulu dengan cursor keyset. Guest hanya melihat komentar client.")
    @ApiResponse(responseCode = "200", description = "Daftar komentar berhasil diambil")
    @ApiResponseNotFound
    @GetMapping
    RestResponse<List<CommentResponse>> listComments(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Cursor halaman berikutnya dari meta.nextCursor")
        @RequestParam(value = "cursor", required = false)
        String cursor,
        @Parameter(description = "Jumlah item per halaman (default 20, maks 100)", example = "20")
        @RequestParam(value = "limit", required = false)
        Integer limit);

    @Operation(
        summary = "Kirim Komentar Task",
        description = "API-21. Mengirim komentar TipTap/ProseMirror JSON, mengekstrak mention & referensi task, serta mencatat aktivitas.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Komentar terkirim"),
        @ApiResponse(
            responseCode = "403",
            description = "FORBIDDEN_TASK_COMMENT / FORBIDDEN_INTERNAL_COMMENT",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "409",
            description = "BOARD_ARCHIVED",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "VALIDATION: isi komentar kosong atau visibilitas tidak valid",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @ApiResponseNotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<CommentResponse> createComment(
        @Parameter(description = "UUID task", required = true)
        @PathVariable("taskId")
        UUID taskId,
        @Parameter(description = "Idempotency key opsional", required = false)
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestBody
        CreateCommentRequest request);
}
```

`CommentController.java`:
```java
package com.hyperdata.proms.module.work.comment.controller;

import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.service.CommentService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CommentController implements CommentApi {

    private final CommentService commentService;

    @Override
    public RestResponse<List<CommentResponse>> listComments(UUID taskId, String cursor, Integer limit) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        CommentCursorResponse<CommentResponse> page = commentService.listComments(taskId, currentUser, cursor, limit);
        return RestResponse.ok(page.items(), page.meta(), Messages.get("comment.list.retrieved"));
    }

    @Override
    public RestResponse<CommentResponse> createComment(
        UUID taskId,
        String idempotencyKey,
        CreateCommentRequest request) {
        CreateCommentRequest.validator.validate(request).throwIfInvalid(ValidationException::new);
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.created(
            commentService.createComment(taskId, currentUser, request),
            Messages.get("comment.created.success"));
    }
}
```

- [ ] **Step 4: Run test to verify pass**

Run: `rtk ./mvnw test -Dtest="CommentControllerTest"`
Expected: PASS.

---

### Task 6: Integrasi `commentCount` pada `TaskService` & Quality Gates

**Files:**
- Modify: `src/main/java/com/hyperdata/proms/module/work/task/service/TaskService.java`
- Modify: `src/test/java/com/hyperdata/proms/module/work/task/service/TaskServiceTest.java`

- [ ] **Step 1: Update `TaskServiceTest.java` to mock `CommentRepository` & assert non-zero `commentCount`**

Inject `@Mock private CommentRepository commentRepository;` into `TaskServiceTest` and stub:
```java
given(commentRepository.countActiveGroupedByTaskIds(Set.of(taskId)))
    .willReturn(List.of(new TaskCommentCountDto(taskId, 4L)));
// assertThat(result.items().getFirst().commentCount()).isEqualTo(4);
```

- [ ] **Step 2: Update `TaskService.java` to inject `CommentRepository` and populate `commentCount`**

In `TaskService.java`:
```java
    private final CommentRepository commentRepository;
```
In `toListItems`:
```java
        Map<UUID, Integer> commentCounts = Lookups.toMap(
            commentRepository.countActiveGroupedByTaskIds(taskIds),
            TaskCommentCountDto::taskId,
            dto -> Math.toIntExact(dto.count()));
```
Replace `0` in `taskMapper.toListItemResponse(...)` with:
```java
            commentCounts.getOrDefault(task.getId(), 0));
```

- [ ] **Step 3: Format and run all quality gates**

Run:
1. `rtk ./mvnw spotless:apply`
2. `rtk ./mvnw test -Dtest="com.hyperdata.proms.module.work.**.*Test,ArchitectureTest,OpenApiConfigTest"`
3. `rtk ./mvnw clean verify`
Expected: PASS across all tests, ArchUnit, OpenAPI, Spotless, and JaCoCo. Do not auto-commit.
