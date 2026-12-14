package com.hyperdata.proms.module.collaboration.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "user_preferences", schema = "proms")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PROTECTED)
public class UserPreference {

    @EmbeddedId
    private UserPreferenceId id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "notification_settings", nullable = false, columnDefinition = "jsonb")
    private String notificationSettings = "{}";

    @Generated(event = EventType.UPDATE)
    @Column(name = "updated_at", nullable = false, updatable = false)
    private Instant updatedAt = Instant.now();
}
