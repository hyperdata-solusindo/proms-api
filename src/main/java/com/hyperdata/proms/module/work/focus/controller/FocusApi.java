package com.hyperdata.proms.module.work.focus.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.work.focus.dto.CreateFocusSessionRequest;
import com.hyperdata.proms.module.work.focus.dto.FocusSessionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

@Tag(name = "Focus", description = "Riwayat dan penyimpanan sesi fokus")
@RequestMapping("/api/v1")
public interface FocusApi {

    @Operation(
        summary = "Riwayat sesi fokus",
        description = "Mengambil sesi fokus user pada rentang tanggal beserta ringkasan mingguan.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Riwayat berhasil diambil"),
        @ApiResponse(
            responseCode = "401",
            description = "Tidak terautentikasi",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "Validasi gagal",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @GetMapping("/focus-sessions")
    RestResponse<List<FocusSessionResponse>> listSessions(
        @Parameter(description = "Tanggal mulai (inklusif)", required = true)
        @RequestParam("from")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate from,
        @Parameter(description = "Tanggal akhir (inklusif)", required = true)
        @RequestParam("to")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate to);

    @Operation(
        summary = "Simpan sesi fokus",
        description = "Menyimpan rentang sesi fokus dan memberikan 1 poin BR-PT-30.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Sesi fokus tersimpan"),
        @ApiResponse(
            responseCode = "401",
            description = "Tidak terautentikasi",
            content = @Content(schema = @Schema(implementation = RestResponse.class))),
        @ApiResponse(
            responseCode = "422",
            description = "Durasi di luar 1 menit-16 jam",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @PostMapping("/focus-sessions")
    @ResponseStatus(HttpStatus.CREATED)
    RestResponse<FocusSessionResponse> save(
        @Parameter(description = "Kunci idempotensi opsional")
        @RequestHeader(value = "Idempotency-Key", required = false)
        String idempotencyKey,
        @RequestBody
        CreateFocusSessionRequest request);
}
