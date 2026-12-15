package com.hyperdata.proms.module.work.task.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import am.ik.yavi.core.ViolationMessage;
import com.hyperdata.proms.module.work.task.constant.TaskLimits;
import com.hyperdata.proms.module.work.task.constant.TaskPriority;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Filter daftar task pada satu board (API-14)")
public record BoardTasksFilter(
    @Schema(
        description = "UUID board",
        example = "0193a1f2-7c4e-7b8a-9d10-2f3e4a5b6c70",
        requiredMode = Schema.RequiredMode.REQUIRED)
    UUID boardId,

    @Schema(description = "Kata kunci pencarian judul/deskripsi task", example = "sensor")
    String q,

    @Schema(description = "Filter berdasarkan workstreamId")
    UUID workstreamId,

    @Schema(description = "Filter berdasarkan assigneeId")
    UUID assigneeId,

    @Schema(
        description = "Filter prioritas task",
        example = TaskPriority.HIGH,
        allowableValues = {
            TaskPriority.LOW, TaskPriority.MEDIUM, TaskPriority.HIGH, TaskPriority.URGENT})
    String priority,

    @Schema(description = "Hanya tampilkan task yang melewati due date", example = "true")
    Boolean overdue,

    @Schema(description = "UUID saved view untuk menerapkan filter tersimpan")
    UUID viewId,

    @Schema(description = "Cursor halaman berikutnya dari meta.nextCursor")
    String cursor,

    @Schema(description = "Jumlah item per halaman (1..100)", example = "20", maximum = "100")
    Integer limit){

    public static final Validator<BoardTasksFilter> validator = ValidatorBuilder.<BoardTasksFilter>of()
        .constraintOnObject(BoardTasksFilter::boardId, "boardId", c -> c
            .notNull()
            .message("boardId wajib diisi"))
        .constraint(BoardTasksFilter::priority, "priority", c -> c
            .predicate(
                p -> p == null || TaskPriority.ALL.contains(p),
                ViolationMessage.of(
                    "priority.invalid",
                    "Priority tidak valid. Pilihan: " + String.join(", ", TaskPriority.ALL))))
        .constraint(BoardTasksFilter::limit, "limit", c -> c
            .greaterThanOrEqual(1)
            .message("Limit minimal 1")
            .lessThanOrEqual(TaskLimits.BOARD_TASKS_MAX_PAGE_SIZE)
            .message("Limit maksimal " + TaskLimits.BOARD_TASKS_MAX_PAGE_SIZE))
        .build();
}
