package com.hyperdata.proms.module.work.board.repository;

import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto;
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

    @Query("""
            SELECT b FROM Board b
            WHERE b.ownerId = :userId
              AND b.deletedAt IS NULL
        """)
    List<Board> findActiveByOwnerId(@Param("userId")
    UUID userId);

    @Query("""
            SELECT b FROM Board b
            WHERE b.key = :key
              AND b.deletedAt IS NULL
        """)
    Optional<Board> findActiveByKey(@Param("key")
    String key);

    @Query("""
            SELECT new com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto(
                b.id, b.key, b.name)
            FROM Board b
            WHERE b.id IN :boardIds
              AND b.deletedAt IS NULL
              AND (LOWER(b.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(b.key) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY b.name ASC, b.id ASC
        """)
    List<BoardSearchHitDto> searchActiveByQuery(
        @Param("q")
        String q,
        @Param("boardIds")
        Collection<UUID> boardIds);
}
