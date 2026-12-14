package com.hyperdata.proms.module.chat.media.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.chat.media.constant.MediaConstants;
import com.hyperdata.proms.module.chat.media.dto.MediaUploadResponse;
import com.hyperdata.proms.module.chat.media.service.ChatMediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat Media", description = "Upload file & media untuk percakapan chat")
public class ChatMediaController {

    private final ChatMediaService chatMediaService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
        summary = "Upload file atau media chat",
        description = "Mengunggah gambar atau dokumen dengan validasi MIME type dan ukuran maksimal 25 MB.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "File berhasil diunggah"),
        @ApiResponse(responseCode = "400", description = "File kosong atau tipe MIME tidak diizinkan"),
        @ApiResponse(responseCode = "413", description = "Ukuran file melebihi batas maksimal")
    })
    public RestResponse<MediaUploadResponse> upload(@RequestPart("file")
    MultipartFile file) {
        MediaUploadResponse response = chatMediaService.upload(file);
        return RestResponse.ok(response, Messages.get(MediaConstants.MSG_UPLOAD_SUCCESS));
    }
}
