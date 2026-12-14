package com.hyperdata.proms.module.work.board.repository;

import com.hyperdata.proms.module.work.board.entity.Board;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BoardRepository extends JpaRepository<Board, UUID>, JpaSpecificationExecutor<Board> {

    @Query("""
            SELECT b FROM Board b
            WHERE b.id = :id
              AND b.deletedAt IS NULL
        """)
    Optional<Board> findActiveById(@Param("id")
    UUID id);

    @Query("""
            SELECT b FROM Board b
            WHERE b.id IN :ids
              AND b.deletedAt IS NULL
        """)
    List<Board> findActiveByIds(@Param("ids")
    Collection<UUID> ids);
}
