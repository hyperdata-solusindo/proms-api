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
