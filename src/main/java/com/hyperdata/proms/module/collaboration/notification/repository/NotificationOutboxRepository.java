package com.hyperdata.proms.module.collaboration.notification.repository;

import com.hyperdata.proms.module.collaboration.notification.entity.NotificationOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxEvent, Long> {
}
