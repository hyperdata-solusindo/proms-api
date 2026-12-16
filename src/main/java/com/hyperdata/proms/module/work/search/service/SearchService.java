package com.hyperdata.proms.module.work.search.service;

import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.TenantScoped;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto;
import com.hyperdata.proms.module.work.client.dto.TaskSearchHitDto;
import com.hyperdata.proms.module.work.search.constant.SearchType;
import com.hyperdata.proms.module.work.search.dto.SearchQueryRequest;
import com.hyperdata.proms.module.work.search.dto.SearchResponse;
import com.hyperdata.proms.module.workspace.client.contract.WorkspaceMemberClient;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@TenantScoped
public class SearchService {

    private static final Pattern TASK_KEY_PATTERN = Pattern.compile("^([A-Za-z0-9_]+)-(\\d+)$");
    private static final int DEFAULT_LIMIT = 20;

    private final BoardClient boardClient;
    private final TaskClient taskClient;
    private final WorkspaceMemberClient workspaceMemberClient;

    @Transactional(readOnly = true)
    public SearchResponse search(CurrentUser currentUser, SearchQueryRequest request) {
        YaviValidator.validateAndThrow(SearchQueryRequest.VALIDATOR, request);

        Set<String> types = parseTypes(request.types());
        int limit = request.limit() == null ? DEFAULT_LIMIT : request.limit();
        Set<UUID> accessibleBoardIds = boardClient.findAccessibleBoardIds(currentUser.userId());
        if (accessibleBoardIds.isEmpty()) {
            return new SearchResponse(null, List.of());
        }

        TaskSearchHitDto exactTask = types.contains(SearchType.TASK)
            ? findExactTask(request.q(), types, accessibleBoardIds)
            : null;

        List<SearchResponse.SearchResult> results = new ArrayList<>();
        if (types.contains(SearchType.TASK)) {
            taskClient.search(request.q(), accessibleBoardIds, limit)
                .stream()
                .map(hit -> new SearchResponse.SearchResult(
                    SearchType.TASK,
                    hit.id(),
                    hit.title(),
                    hit.key() + " · " + hit.boardName()))
                .forEach(results::add);
        }
        if (types.contains(SearchType.BOARD)) {
            boardClient.search(request.q(), accessibleBoardIds, limit)
                .stream()
                .map(this::toBoardResult)
                .forEach(results::add);
        }
        if (types.contains(SearchType.PERSON)) {
            workspaceMemberClient.search(request.q(), currentUser.activeTenantId(), limit)
                .stream()
                .map(this::toPersonResult)
                .forEach(results::add);
        }

        return new SearchResponse(exactTask, results.stream().limit(limit).toList());
    }

    private Set<String> parseTypes(String rawTypes) {
        if (rawTypes == null || rawTypes.isBlank()) {
            return new LinkedHashSet<>(SearchType.ALL);
        }
        return Arrays.stream(rawTypes.split(","))
            .map(String::trim)
            .map(type -> type.toLowerCase(Locale.ROOT))
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    private TaskSearchHitDto findExactTask(
        String q,
        Set<String> types,
        Set<UUID> accessibleBoardIds) {
        Matcher matcher = TASK_KEY_PATTERN.matcher(q.trim());
        if (!matcher.matches() || !types.contains(SearchType.TASK)) {
            return null;
        }
        String boardKey = matcher.group(1).toUpperCase(Locale.ROOT);
        int number;
        try {
            number = Integer.parseInt(matcher.group(2));
        } catch (NumberFormatException ex) {
            return null;
        }
        return boardClient.findByKey(boardKey)
            .filter(board -> accessibleBoardIds.contains(board.id()))
            .flatMap(board -> taskClient.findByBoardAndNumber(board.id(), number))
            .orElse(null);
    }

    private SearchResponse.SearchResult toBoardResult(BoardSearchHitDto board) {
        return new SearchResponse.SearchResult(
            SearchType.BOARD,
            board.id(),
            board.name(),
            board.key());
    }

    private SearchResponse.SearchResult toPersonResult(WorkspaceMemberDto member) {
        return new SearchResponse.SearchResult(
            SearchType.PERSON,
            member.id(),
            member.name(),
            member.email());
    }
}
