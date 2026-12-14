package com.hyperdata.proms.module.collaboration.notification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.exception.ResourceNotFoundException;
import com.hyperdata.proms.common.exception.ValidationException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.collaboration.notification.constant.NotificationErrorCode;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxMetaResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.InboxPageResult;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationActorDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationApprovalDto;
import com.hyperdata.proms.module.collaboration.notification.dto.NotificationItemResponse;
import com.hyperdata.proms.module.collaboration.notification.dto.ReadAllNotificationsResponse;
import com.hyperdata.proms.module.collaboration.notification.service.InboxService;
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
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("InboxController Standalone Tests")
class InboxControllerTest {

    @Mock
    private InboxService inboxService;

    @InjectMocks
    private InboxController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        CurrentUser principal = new CurrentUser(UUID.randomUUID(), "user@acme.id", UUID.randomUUID(), "owner", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .setMessageConverters(new MappingJackson2HttpMessageConverter(new ObjectMapper().findAndRegisterModules()))
            .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN inbox items WHEN GET /api/v1/inbox THEN returns 200 with data and meta")
    void givenInboxItems_whenGetInbox_thenReturns200WithDataAndMeta() throws Exception {
        NotificationItemResponse item = new NotificationItemResponse(
            UUID.randomUUID(), "mention", new NotificationActorDto(UUID.randomUUID(), "Budi"),
            null, null, "Mentioned you", null, 1, false, null, null, Instant.now());
        InboxPageResult page = new InboxPageResult(
            List.of(item),
            new InboxMetaResponse("cursor-1", 3L, 1L, Map.of("mention", 3L)));

        given(inboxService.listInbox(any(), any())).willReturn(page);

        mockMvc.perform(get("/api/v1/inbox"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].type").value("mention"))
            .andExpect(jsonPath("$.meta.unreadCount").value(3))
            .andExpect(jsonPath("$.meta.nextCursor").value("cursor-1"));
    }

    @Test
    @DisplayName("GIVEN missing notification WHEN PATCH /api/v1/inbox/{id} THEN returns 404")
    void givenMissingNotification_whenPatchNotification_thenReturns404() throws Exception {
        UUID notifId = UUID.randomUUID();
        given(inboxService.updateNotification(eq(notifId), any(), any()))
            .willThrow(new ResourceNotFoundException(NotificationErrorCode.NOTIFICATION_NOT_FOUND, "Not found"));

        mockMvc.perform(patch("/api/v1/inbox/{id}", notifId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"snoozedUntil\":null}"))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GIVEN unread notifications WHEN POST /api/v1/inbox/read-all THEN returns 200 with updatedCount")
    void givenUnreadNotifications_whenPostReadAll_thenReturns200() throws Exception {
        given(inboxService.markAllAsRead(any())).willReturn(new ReadAllNotificationsResponse(5));

        mockMvc.perform(post("/api/v1/inbox/read-all"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.updatedCount").value(5));
    }

    @Test
    @DisplayName("GIVEN approval notification WHEN POST /api/v1/inbox/{id}/decision THEN returns 200 or 422")
    void givenApproval_whenPostDecision_thenReturnsExpectedStatus() throws Exception {
        UUID notifId = UUID.randomUUID();
        NotificationItemResponse approved = new NotificationItemResponse(
            notifId, "approval", null, null, null, "Expense", null, 1, true, null,
            new NotificationApprovalDto("expense", UUID.randomUUID(), false, "approved", null), Instant.now());

        given(inboxService.decideNotification(eq(notifId), any(), any(), any())).willReturn(approved);

        mockMvc.perform(post("/api/v1/inbox/{id}/decision", notifId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"decision\":\"approved\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.approval.decision").value("approved"));

        given(inboxService.decideNotification(eq(notifId), any(), any(), any()))
            .willThrow(new ValidationException(NotificationErrorCode.BR_NT_REASON_REQUIRED, "Reason required", null,
                List.of()));

        mockMvc.perform(post("/api/v1/inbox/{id}/decision", notifId)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"decision\":\"rejected\"}"))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.error.code").value(NotificationErrorCode.BR_NT_REASON_REQUIRED));
    }
}
