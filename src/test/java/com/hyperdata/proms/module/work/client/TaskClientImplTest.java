package com.hyperdata.proms.module.work.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.hyperdata.proms.module.work.board.entity.Board;
import com.hyperdata.proms.module.work.board.repository.BoardRepository;
import com.hyperdata.proms.module.work.client.dto.TaskRefDto;
import com.hyperdata.proms.module.work.client.impl.TaskClientImpl;
import com.hyperdata.proms.module.work.task.entity.Task;
import com.hyperdata.proms.module.work.task.repository.TaskRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaskClientImplTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private BoardRepository boardRepository;

    @InjectMocks
    private TaskClientImpl taskClient;

    @Test
    @DisplayName("GIVEN active tasks WHEN findRefsByIds THEN returns TaskRefDto with formatted board key")
    void givenActiveTasks_whenFindRefsByIds_thenReturnsFormattedTaskRefs() {
        UUID taskId = UUID.randomUUID();
        UUID boardId = UUID.randomUUID();

        Task task = new Task();
        task.setId(taskId);
        task.setBoardId(boardId);
        task.setNumber(42);
        task.setTitle("Implement inbox");

        Board board = new Board();
        board.setId(boardId);
        board.setKey("PRJ");

        given(taskRepository.findActiveByIds(List.of(taskId))).willReturn(List.of(task));
        given(boardRepository.findActiveByIds(Set.of(boardId))).willReturn(List.of(board));

        List<TaskRefDto> refs = taskClient.findRefsByIds(List.of(taskId));

        assertThat(refs).hasSize(1);
        assertThat(refs.getFirst().id()).isEqualTo(taskId);
        assertThat(refs.getFirst().key()).isEqualTo("PRJ-42");
        assertThat(refs.getFirst().title()).isEqualTo("Implement inbox");
    }
}
