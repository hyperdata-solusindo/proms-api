package com.hyperdata.proms.module.work.search.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.search.dto.SearchResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Search", description = "Pencarian global task, board, dan orang")
@RequestMapping("/api/v1")
public interface SearchApi {

    @Operation(
        summary = "Pencarian global",
        description = "Mencari task pada board yang dapat diakses user, board, dan anggota tenant.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Hasil pencarian berhasil diambil"),
        @ApiResponse(
            responseCode = "401",
            description = "Tidak terautentikasi",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "Validasi gagal",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @GetMapping("/search")
    RestResponse<SearchResponse> search(
        @Parameter(description = "Kata kunci pencarian (1-100 karakter)", required = true)
        @RequestParam("q")
        String q,
        @Parameter(description = "Tipe: task,board,person (koma, default semua)")
        @RequestParam(value = "types", required = false)
        String types,
        @Parameter(description = "Batas hasil (1-100, default 20)")
        @RequestParam(value = "limit", required = false)
        Integer limit);
}
