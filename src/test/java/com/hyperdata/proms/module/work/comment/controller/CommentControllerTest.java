package com.hyperdata.proms.module.work.comment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.client.dto.TaskUserDto;
import com.hyperdata.proms.module.work.comment.constant.CommentVisibility;
import com.hyperdata.proms.module.work.comment.dto.CommentCursorResponse;
import com.hyperdata.proms.module.work.comment.dto.CommentResponse;
import com.hyperdata.proms.module.work.comment.dto.CreateCommentRequest;
import com.hyperdata.proms.module.work.comment.service.CommentService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class CommentControllerTest {

    @Mock
    private CommentService commentService;

    @InjectMocks
    private CommentController controller;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(UUID.randomUUID(), "user@proms.co.id", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/tasks/{taskId}/comments THEN returns 200")
    void givenAuthenticatedUser_whenListComments_thenReturns200() throws Exception {
        UUID taskId = UUID.randomUUID();
        CommentResponse item = new CommentResponse(
            UUID.randomUUID(), taskId,
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null),
            Map.of("type", "doc"), "Halo", CommentVisibility.INTERNAL,
            List.of(), null, Instant.now(), Instant.now());

        given(commentService.listComments(eq(taskId), eq(currentUser), any(), any()))
            .willReturn(new CommentCursorResponse<>(List.of(item), null));

        mockMvc.perform(get("/api/v1/tasks/{taskId}/comments", taskId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data[0].bodyText").value("Halo"));
    }

    @Test
    @DisplayName("GIVEN valid comment payload WHEN POST /api/v1/tasks/{taskId}/comments THEN returns 201 Created")
    void givenValidPayload_whenCreateComment_thenReturns201() throws Exception {
        UUID taskId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(
            Map.of("type", "doc", "content", List.of()), CommentVisibility.INTERNAL);
        CommentResponse res = new CommentResponse(
            UUID.randomUUID(), taskId,
            new TaskUserDto(currentUser.userId(), "Rina A", "RA", null),
            req.body(), "Siap", CommentVisibility.INTERNAL,
            List.of(), null, Instant.now(), Instant.now());

        given(commentService.createComment(eq(taskId), eq(currentUser), any())).willReturn(res);

        mockMvc.perform(post("/api/v1/tasks/{taskId}/comments", taskId)
            .header("Idempotency-Key", "7f3c2a1e-mob-0001")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.statusCode").value(201))
            .andExpect(jsonPath("$.data.bodyText").value("Siap"));
    }

    @Test
    @DisplayName("GIVEN empty body WHEN POST /api/v1/tasks/{taskId}/comments THEN returns 422 VALIDATION")
    void givenEmptyBody_whenCreateComment_thenReturns422() throws Exception {
        UUID taskId = UUID.randomUUID();
        CreateCommentRequest req = new CreateCommentRequest(Map.of(), CommentVisibility.INTERNAL);

        mockMvc.perform(post("/api/v1/tasks/{taskId}/comments", taskId)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(req)))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value("VALIDATION"));
    }
}
