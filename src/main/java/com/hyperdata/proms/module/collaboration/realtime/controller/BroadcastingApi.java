package com.hyperdata.proms.module.collaboration.realtime.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Realtime", description = "Otorisasi kanal WebSocket privat")
@RequestMapping("/api/v1")
public interface BroadcastingApi {

    @Operation(
        summary = "Otorisasi kanal realtime",
        description = "Menghasilkan signature HMAC Pusher/Reverb untuk kanal privat. Respons mentah tanpa envelope.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Signature berhasil dibuat"),
        @ApiResponse(responseCode = "400", description = "Format kanal tidak valid"),
        @ApiResponse(responseCode = "401", description = "Tidak terautentikasi"),
        @ApiResponse(responseCode = "403", description = "User tidak berhak pada kanal")
    })
    @PostMapping(
        value = "/broadcasting/auth",
        consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    Map<String, String> authorize(
        @Parameter(description = "Socket ID dari klien Pusher/Reverb") @RequestParam("socket_id")
        String socketId,
        @Parameter(description = "Nama kanal privat") @RequestParam("channel_name")
        String channelName);
}
