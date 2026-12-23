package com.hyperdata.proms.module.work.client.impl;

import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.util.Lookups;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.board.constant.BoardMemberRole;
import com.hyperdata.proms.module.work.board.constant.BoardStatus;
import com.hyperdata.proms.module.work.board.dto.BoardMemberRoleDto;
import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.board.entity.BoardColumn;
import com.hyperdata.proms.module.work.board.entity.BoardMember;
import com.hyperdata.proms.module.work.board.entity.BoardSavedView;
import com.hyperdata.proms.module.work.board.entity.Milestone;
import com.hyperdata.proms.module.work.board.entity.Workstream;
import com.hyperdata.proms.module.work.board.repository.BoardColumnRepository;
import com.hyperdata.proms.module.work.board.repository.BoardMemberRepository;
import com.hyperdata.proms.module.work.board.repository.BoardRepository;
import com.hyperdata.proms.module.work.board.repository.BoardSavedViewRepository;
import com.hyperdata.proms.module.work.board.repository.MilestoneRepository;
import com.hyperdata.proms.module.work.board.repository.WorkstreamRepository;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.dto.BoardPermissionDto;
import com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto;
import com.hyperdata.proms.module.work.client.dto.BoardSummaryDto;
import com.hyperdata.proms.module.work.client.dto.BoardTaskCreationContextDto;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BoardClientImpl implements BoardClient {

    private final BoardRepository boardRepository;
    private final BoardMemberRepository boardMemberRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final WorkstreamRepository workstreamRepository;
    private final MilestoneRepository milestoneRepository;
    private final BoardSavedViewRepository boardSavedViewRepository;

    @Override
    public boolean hasAccess(UUID boardId, UUID userId) {
        Optional<Board> boardOpt = boardRepository.findActiveById(boardId);
        if (boardOpt.isEmpty()) {
            return false;
        }
        return boardOpt.get().getOwnerId().equals(userId) ||
            boardMemberRepository.findByBoardIdAndUserId(boardId, userId).isPresent();
    }

    @Override
    public Optional<BoardPermissionDto> getPermission(UUID boardId, UUID userId) {
        Optional<Board> boardOpt = boardRepository.findActiveById(boardId);
        if (boardOpt.isEmpty()) {
            return Optional.empty();
        }
        Board board = boardOpt.get();
        boolean isOwner = board.getOwnerId().equals(userId);
        Optional<BoardMember> memberOpt = boardMemberRepository.findByBoardIdAndUserId(boardId, userId);
        if (!isOwner && memberOpt.isEmpty()) {
            return Optional.empty();
        }

        String role = memberOpt.map(BoardMember::getRole)
            .orElse(isOwner ? BoardMemberRole.OWNER : BoardMemberRole.VIEWER);
        boolean memberIsOwner = isOwner || memberOpt.map(BoardMember::getIsOwner).orElse(false);

        return Optional.of(new BoardPermissionDto(
            boardId,
            userId,
            role,
            memberIsOwner,
            board.getStatus()));
    }

    @Override
    public void validateForTaskCreation(UUID boardId, UUID workstreamId, UUID columnId) {
        Board board = boardRepository.findActiveById(boardId)
            .orElseThrow(() -> new ResourceNotFoundException("Board", boardId));

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(board.getStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("board.error.archived"),
                HttpStatus.CONFLICT);
        }

        boardColumnRepository.findActiveColumnById(columnId, boardId)
            .orElseThrow(() -> new ResourceNotFoundException("BoardColumn", columnId));

        if (workstreamId != null) {
            workstreamRepository.findActiveWorkstreamById(workstreamId, boardId)
                .orElseThrow(() -> new ResourceNotFoundException("Workstream", workstreamId));
        }
    }

    @Override
    public Optional<BoardSummaryDto> findById(UUID boardId) {
        return boardRepository.findActiveById(boardId)
            .map(b -> new BoardSummaryDto(b.getId(), b.getKey(), b.getName(), b.getStatus()));
    }

    @Override
    public List<BoardSummaryDto> findByIds(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return List.of();
        }
        return boardRepository.findActiveByIds(boardIds)
            .stream()
            .map(b -> new BoardSummaryDto(b.getId(), b.getKey(), b.getName(), b.getStatus()))
            .toList();
    }

    @Override
    public Map<UUID, BoardPermissionDto> getPermissions(Collection<UUID> boardIds, UUID userId) {
        if (boardIds == null || boardIds.isEmpty() || userId == null) {
            return Map.of();
        }
        List<Board> boards = boardRepository.findActiveByIds(boardIds);
        if (boards.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> memberRoles = Lookups.toMap(
            boardMemberRepository.findRolesByUserAndBoardIds(userId, boardIds),
            BoardMemberRoleDto::boardId,
            BoardMemberRoleDto::role);

        Map<UUID, BoardPermissionDto> permissions = new HashMap<>();
        for (Board board : boards) {
            boolean isOwner = userId.equals(board.getOwnerId());
            String memberRole = memberRoles.get(board.getId());
            if (!isOwner && memberRole == null) {
                continue;
            }
            String role = memberRole != null ? memberRole : BoardMemberRole.OWNER;
            permissions.put(
                board.getId(),
                new BoardPermissionDto(board.getId(), userId, role, isOwner, board.getStatus()));
        }
        return permissions;
    }

    @Override
    public Map<UUID, String> getColumnCategories(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            boardColumnRepository.findActiveColumnsByBoardIds(boardIds),
            BoardColumn::getId,
            BoardColumn::getCategory);
    }

    @Override
    public Map<UUID, String> getColumnNames(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            boardColumnRepository.findActiveColumnsByBoardIds(boardIds),
            BoardColumn::getId,
            BoardColumn::getName);
    }

    @Override
    public Map<UUID, String> getWorkstreamNames(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            workstreamRepository.findActiveWorkstreamsByBoardIds(boardIds),
            Workstream::getId,
            Workstream::getName);
    }

    @Override
    public Map<UUID, String> getMilestoneNames(Collection<UUID> boardIds) {
        if (boardIds == null || boardIds.isEmpty()) {
            return Map.of();
        }
        return Lookups.toMap(
            milestoneRepository.findActiveMilestonesByBoardIds(boardIds),
            Milestone::getId,
            Milestone::getName);
    }

    @Override
    public BoardTaskCreationContextDto resolveTaskCreationContext(
        UUID boardId,
        UUID userId,
        UUID workstreamId,
        UUID columnId) {
        Board board = boardRepository.findActiveById(boardId)
            .orElseThrow(() -> new ResourceNotFoundException("Board", boardId));

        boolean isOwner = board.getOwnerId().equals(userId);
        Optional<BoardMember> memberOpt = boardMemberRepository.findByBoardIdAndUserId(boardId, userId);
        if (!isOwner && memberOpt.isEmpty()) {
            throw new ResourceNotFoundException("Board", boardId);
        }

        String role = memberOpt.map(BoardMember::getRole).orElse(BoardMemberRole.OWNER);
        if (BoardMemberRole.VIEWER.equalsIgnoreCase(role) || BoardMemberRole.GUEST.equalsIgnoreCase(role)) {
            throw new BusinessException(
                "FORBIDDEN_TASK_CREATE",
                Messages.get("task.error.forbidden_create"),
                HttpStatus.FORBIDDEN);
        }

        if (BoardStatus.ARCHIVED.equalsIgnoreCase(board.getStatus())) {
            throw new BusinessException(
                CommonErrorCode.BOARD_ARCHIVED,
                Messages.get("board.error.archived"),
                HttpStatus.CONFLICT);
        }

        boardColumnRepository.findActiveColumnById(columnId, boardId)
            .orElseThrow(() -> new ResourceNotFoundException("BoardColumn", columnId));

        if (workstreamId != null) {
            workstreamRepository.findActiveWorkstreamById(workstreamId, boardId)
                .orElseThrow(() -> new ResourceNotFoundException("Workstream", workstreamId));
        }

        return new BoardTaskCreationContextDto(
            board.getId(),
            board.getKey(),
            board.getName(),
            board.getStatus(),
            columnId,
            workstreamId,
            role);
    }

    @Override
    public Optional<Map<String, Object>> findSavedViewFilters(UUID boardId, UUID viewId, UUID userId) {
        if (boardId == null || viewId == null || userId == null) {
            return Optional.empty();
        }
        return boardSavedViewRepository.findActiveByIdAndBoardIdAndUserId(viewId, boardId, userId)
            .map(BoardSavedView::getFilters);
    }

    @Override
    public Set<UUID> findMemberUserIds(UUID boardId) {
        if (boardId == null) {
            return Set.of();
        }
        Set<UUID> userIds = boardMemberRepository.findByBoardId(boardId)
            .stream()
            .map(BoardMember::getUserId)
            .collect(Collectors.toSet());
        boardRepository.findActiveById(boardId).ifPresent(b -> userIds.add(b.getOwnerId()));
        return userIds;
    }

    @Override
    public Set<UUID> findAccessibleBoardIds(UUID userId) {
        if (userId == null) {
            return Set.of();
        }
        Set<UUID> candidateIds = new LinkedHashSet<>(boardMemberRepository.findBoardIdsByUser(userId));
        boardRepository.findActiveByOwnerId(userId)
            .stream()
            .map(Board::getId)
            .forEach(candidateIds::add);
        if (candidateIds.isEmpty()) {
            return Set.of();
        }
        return boardRepository.findActiveByIds(candidateIds)
            .stream()
            .map(Board::getId)
            .collect(Collectors.toSet());
    }

    @Override
    public Optional<BoardSearchHitDto> findByKey(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return boardRepository.findActiveByKey(key)
            .map(board -> new BoardSearchHitDto(board.getId(), board.getKey(), board.getName()));
    }

    @Override
    public List<BoardSearchHitDto> search(String q, Collection<UUID> boardIds, int limit) {
        if (q == null || q.isBlank() || boardIds == null || boardIds.isEmpty() || limit <= 0) {
            return List.of();
        }
        return boardRepository.searchActiveByQuery(q, boardIds)
            .stream()
            .limit(limit)
            .toList();
    }
}
