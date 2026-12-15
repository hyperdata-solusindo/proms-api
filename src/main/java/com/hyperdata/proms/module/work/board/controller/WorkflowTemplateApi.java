package com.hyperdata.proms.module.work.board.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.board.dto.WorkflowTemplateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Boards", description = "Manajemen board, kolom, workstream, member, saved views, dan template workflow")
@RequestMapping("/api/v1")
public interface WorkflowTemplateApi {

    @Operation(
        summary = "Daftar Template Workflow",
        description = "API-50. Mengambil daftar template workflow beserta kolom bawaannya.")
    @ApiResponse(responseCode = "200", description = "Daftar template workflow berhasil diambil")
    @GetMapping("/workflow-templates")
    RestResponse<List<WorkflowTemplateResponse>> getWorkflowTemplates();
}
