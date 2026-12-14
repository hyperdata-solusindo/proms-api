package com.hyperdata.proms.module.chat.channel.entity;

import com.hyperdata.proms.module.chat.channel.constant.ChatChannelScope;
import com.hyperdata.proms.module.chat.channel.constant.ChatChannelType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "chat_channels", schema = "proms")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatChannel {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "board_id")
    private UUID boardId;

    @Column(name = "workstream_id")
    private UUID workstreamId;

    @Column(name = "name", nullable = false, columnDefinition = "public.citext")
    private String name;

    @Builder.Default
    @Column(name = "description")
    private String description = "";

    @Builder.Default
    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @Column(name = "scope", nullable = false)
    private String scope = ChatChannelScope.WORKSPACE;

    @Builder.Default
    @Column(name = "type", nullable = false)
    private String type = ChatChannelType.PUBLIC;

    @Column(name = "slug")
    private String slug;

    @Builder.Default
    @Column(name = "topic")
    private String topic = "";

    @Builder.Default
    @Column(name = "is_archived", nullable = false)
    private boolean isArchived = false;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Column(name = "archived_by")
    private UUID archivedBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.description == null) {
            this.description = "";
        }
        if (this.topic == null) {
            this.topic = "";
        }
        if (this.scope == null) {
            this.scope = ChatChannelScope.WORKSPACE;
        }
        if (this.type == null) {
            this.type = ChatChannelType.PUBLIC;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
