package com.hyperdata.proms.module.work.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.client.contract.BoardClient;
import com.hyperdata.proms.module.work.client.contract.TaskClient;
import com.hyperdata.proms.module.work.client.dto.BoardSearchHitDto;
import com.hyperdata.proms.module.work.client.dto.TaskSearchHitDto;
import com.hyperdata.proms.module.work.search.dto.SearchQueryRequest;
import com.hyperdata.proms.module.work.search.dto.SearchResponse;
import com.hyperdata.proms.module.workspace.client.contract.WorkspaceMemberClient;
import com.hyperdata.proms.module.workspace.client.dto.WorkspaceMemberDto;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("SearchService Unit Tests")
class SearchServiceTest {

    @Mock
    private BoardClient boardClient;

    @Mock
    private TaskClient taskClient;

    @Mock
    private WorkspaceMemberClient workspaceMemberClient;

    private SearchService service;
    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        service = new SearchService(boardClient, taskClient, workspaceMemberClient);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "alex@example.com", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("Given q with KEY-NUMBER, When search, Then returns exactTask and typed results")
    void search_taskKey_returnsExactTaskAndResults() {
        UUID boardId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        BoardSearchHitDto boardHit = new BoardSearchHitDto(boardId, "NB", "Nusa Bioscience");
        TaskSearchHitDto taskHit = new TaskSearchHitDto(taskId, "NB-12", "Integrasi sensor", "Nusa Bioscience");

        when(boardClient.findAccessibleBoardIds(userId)).thenReturn(Set.of(boardId));
        when(boardClient.findByKey("NB")).thenReturn(Optional.of(boardHit));
        when(taskClient.findByBoardAndNumber(boardId, 12)).thenReturn(Optional.of(taskHit));
        when(taskClient.search("NB-12", Set.of(boardId), 20)).thenReturn(List.of(taskHit));
        when(boardClient.search("NB-12", Set.of(boardId), 20)).thenReturn(List.of(boardHit));
        when(workspaceMemberClient.search("NB-12", tenantId, 20))
            .thenReturn(List.of(new WorkspaceMemberDto(userId, "Alex", "alex@example.com", null)));

        SearchResponse response = service.search(currentUser, new SearchQueryRequest("NB-12", null, null));

        assertThat(response.exactTask()).isEqualTo(taskHit);
        assertThat(response.results()).hasSize(3);
        assertThat(response.results().getFirst().type()).isEqualTo("task");
        assertThat(response.results().getFirst().subtitle()).isEqualTo("NB-12 · Nusa Bioscience");
        assertThat(response.results()).extracting(SearchResponse.SearchResult::type)
            .containsExactly("task", "board", "person");
    }

    @Test
    @DisplayName("Given types=board, When search, Then skips task and person clients")
    void search_boardOnly_skipsOtherTypes() {
        UUID boardId = UUID.randomUUID();
        BoardSearchHitDto boardHit = new BoardSearchHitDto(boardId, "NB", "Nusa Bioscience");
        when(boardClient.findAccessibleBoardIds(userId)).thenReturn(Set.of(boardId));
        when(boardClient.search("Nusa", Set.of(boardId), 5)).thenReturn(List.of(boardHit));

        SearchResponse response = service.search(currentUser, new SearchQueryRequest("Nusa", "board", 5));

        assertThat(response.exactTask()).isNull();
        assertThat(response.results()).hasSize(1);
        assertThat(response.results().getFirst().type()).isEqualTo("board");
        verify(taskClient, never()).search(any(), any(), anyInt());
        verify(workspaceMemberClient, never()).search(any(), any(), anyInt());
    }

    @Test
    @DisplayName("Given no accessible board, When search, Then returns empty response")
    void search_noAccessibleBoard_returnsEmpty() {
        when(boardClient.findAccessibleBoardIds(userId)).thenReturn(Set.of());

        SearchResponse response = service.search(currentUser, new SearchQueryRequest("anything", null, null));

        assertThat(response.exactTask()).isNull();
        assertThat(response.results()).isEmpty();
        verify(taskClient, never()).search(any(), any(), anyInt());
    }

    @Test
    @DisplayName("Given blank q, When search, Then throws ValidationException")
    void search_blankQuery_throwsValidationException() {
        assertThatThrownBy(() -> service.search(currentUser, new SearchQueryRequest(" ", null, null)))
            .isInstanceOf(ValidationException.class);
        verify(boardClient, never()).findAccessibleBoardIds(any());
    }

    @Test
    @DisplayName("Given KEY-NUMBER on inaccessible board, When search, Then exactTask is null")
    void search_inaccessibleExactTask_returnsNull() {
        UUID boardId = UUID.randomUUID();
        when(boardClient.findAccessibleBoardIds(userId)).thenReturn(Set.of(boardId));
        when(boardClient.findByKey("NB")).thenReturn(
            Optional.of(new BoardSearchHitDto(UUID.randomUUID(), "NB", "Private")));

        SearchResponse response = service.search(currentUser, new SearchQueryRequest("NB-12", "task", 20));

        assertThat(response.exactTask()).isNull();
        verify(taskClient, never()).findByBoardAndNumber(any(), any());
    }
}
