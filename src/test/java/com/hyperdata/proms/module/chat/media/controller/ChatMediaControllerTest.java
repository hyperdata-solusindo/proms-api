package com.hyperdata.proms.module.chat.media.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.module.chat.media.dto.MediaUploadResponse;
import com.hyperdata.proms.module.chat.media.service.ChatMediaService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class ChatMediaControllerTest {

    @Mock
    private ChatMediaService chatMediaService;

    @InjectMocks
    private ChatMediaController chatMediaController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(chatMediaController).build();
    }

    @Test
    @DisplayName("Given valid multipart file, When POST /api/v1/chat/upload is called, Then returns 201 with attachment metadata")
    void uploadReturns201() throws Exception {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        MediaUploadResponse response = new MediaUploadResponse(
            id,
            "photo.png",
            "image/png",
            9L,
            "tenant/chat/2026/12/file.png",
            userId,
            Instant.now());

        when(chatMediaService.upload(any())).thenReturn(response);

        MockMultipartFile file = new MockMultipartFile(
            "file", "photo.png", "image/png", "png-bytes".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/chat/upload").file(file))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.id").value(id.toString()))
            .andExpect(jsonPath("$.data.fileName").value("photo.png"))
            .andExpect(jsonPath("$.data.mimeType").value("image/png"));
    }
}
