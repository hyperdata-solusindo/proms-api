package com.hyperdata.proms.module.work.search.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.module.work.search.dto.SearchQueryRequest;
import com.hyperdata.proms.module.work.search.dto.SearchResponse;
import com.hyperdata.proms.module.work.search.service.SearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class SearchController implements SearchApi {

    private final SearchService searchService;

    @Override
    public RestResponse<SearchResponse> search(String q, String types, Integer limit) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        SearchResponse response = searchService.search(
            currentUser, new SearchQueryRequest(q, types, limit));
        return RestResponse.ok(response, Messages.get("search.success"));
    }
}
