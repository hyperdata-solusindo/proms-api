package com.hyperdata.proms.module.work.comment.repository;

import com.hyperdata.proms.module.work.comment.entity.CommentOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentOutboxRepository extends JpaRepository<CommentOutboxEvent, Long> {
}
