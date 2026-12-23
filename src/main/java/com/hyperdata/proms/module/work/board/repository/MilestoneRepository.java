package com.hyperdata.proms.module.work.board.repository;

import com.hyperdata.proms.module.work.board.entity.Milestone;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MilestoneRepository extends JpaRepository<Milestone, UUID> {

    @Query("""
            SELECT m FROM Milestone m
            WHERE m.boardId IN :boardIds
              AND m.deletedAt IS NULL
        """)
    List<Milestone> findActiveMilestonesByBoardIds(@Param("boardIds")
    Collection<UUID> boardIds);
}
