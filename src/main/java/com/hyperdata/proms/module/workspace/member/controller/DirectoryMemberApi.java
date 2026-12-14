package com.hyperdata.proms.module.workspace.member.controller;

import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.workspace.member.dto.DirectoryMemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Workspace Directory", description = "Active tenant member directory lookup")
@RequestMapping("/api/v1/directory/members")
public interface DirectoryMemberApi {

    @GetMapping
    @Operation(
        summary = "Search active directory members",
        description = "Returns paginated active members in the current tenant")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Directory members retrieved successfully"),
        @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    RestResponse<PageResponse<DirectoryMemberResponse>> searchMembers(
        @RequestParam(name = "q", required = false)
        String query,
        @RequestParam(name = "page", defaultValue = "0")
        int page,
        @RequestParam(name = "size", defaultValue = "20")
        int size);
}
