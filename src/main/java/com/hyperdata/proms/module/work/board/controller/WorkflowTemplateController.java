package com.hyperdata.proms.module.work.board.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.work.board.dto.WorkflowTemplateResponse;
import com.hyperdata.proms.module.work.board.service.BoardService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class WorkflowTemplateController implements WorkflowTemplateApi {

    private final BoardService boardService;

    @Override
    public RestResponse<List<WorkflowTemplateResponse>> getWorkflowTemplates() {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return RestResponse.ok(boardService.getWorkflowTemplates(currentUser), "Template workflow berhasil diambil");
    }
}
