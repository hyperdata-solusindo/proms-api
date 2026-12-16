package com.hyperdata.proms.module.work.search.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hyperdata.proms.common.exception.GlobalExceptionHandler;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.work.client.dto.TaskSearchHitDto;
import com.hyperdata.proms.module.work.search.dto.SearchQueryRequest;
import com.hyperdata.proms.module.work.search.dto.SearchResponse;
import com.hyperdata.proms.module.work.search.service.SearchService;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
@DisplayName("SearchController Unit Tests")
class SearchControllerTest {

    @Mock
    private SearchService searchService;

    @InjectMocks
    private SearchController controller;

    private MockMvc mockMvc;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        currentUser = new CurrentUser(
            UUID.randomUUID(), "alex@example.com", UUID.randomUUID(), "member", 1L);
        SecurityContextHolder.getContext()
            .setAuthentication(new UsernamePasswordAuthenticationToken(currentUser, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GIVEN authenticated user WHEN GET /api/v1/search THEN returns 200 with results")
    void search_returns200() throws Exception {
        TaskSearchHitDto hit = new TaskSearchHitDto(
            UUID.randomUUID(), "NB-12", "Integrasi sensor", "Nusa Bioscience");
        SearchResponse response = new SearchResponse(hit, List.of(
            new SearchResponse.SearchResult("task", hit.id(), hit.title(), "NB-12 · Nusa Bioscience")));
        when(searchService.search(eq(currentUser), any(SearchQueryRequest.class))).thenReturn(response);

        mockMvc.perform(get("/api/v1/search").param("q", "NB-12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.statusCode").value(200))
            .andExpect(jsonPath("$.data.exactTask.key").value("NB-12"))
            .andExpect(jsonPath("$.data.results[0].type").value("task"));

        verify(searchService).search(
            eq(currentUser), eq(new SearchQueryRequest("NB-12", null, null)));
    }
}
