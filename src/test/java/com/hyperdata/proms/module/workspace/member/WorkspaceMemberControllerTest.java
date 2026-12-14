package com.hyperdata.proms.module.workspace.member;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.response.PageResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.workspace.member.constant.WorkspaceRole;
import com.hyperdata.proms.module.workspace.member.controller.DirectoryMemberController;
import com.hyperdata.proms.module.workspace.member.dto.DirectoryMemberResponse;
import com.hyperdata.proms.module.workspace.member.service.WorkspaceMemberService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class WorkspaceMemberControllerTest {

    @Mock
    private WorkspaceMemberService workspaceMemberService;

    @InjectMocks
    private DirectoryMemberController directoryMemberController;

    private MockMvc mockMvc;
    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        CurrentUser principal = new CurrentUser(UUID.randomUUID(), "admin@example.com", tenantId, WorkspaceRole.ADMIN,
            1L);
        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        mockMvc = MockMvcBuilders.standaloneSetup(directoryMemberController).build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Given authenticated tenant, When GET /api/v1/directory/members, Then returns 200 with member list")
    void shouldReturnDirectoryMembers() throws Exception {
        DirectoryMemberResponse member = new DirectoryMemberResponse(UUID.randomUUID(), "Budi Santoso",
            "budi@example.com", null);
        PageResponse<DirectoryMemberResponse> page = PageResponse
            .from(new PageImpl<>(List.of(member), PageRequest.of(0, 20), 1));

        when(workspaceMemberService.searchDirectoryMembers(eq(tenantId), eq("budi"), anyInt(), anyInt()))
            .thenReturn(page);

        mockMvc.perform(get("/api/v1/directory/members").param("q", "budi"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].email").value("budi@example.com"));
    }
}
