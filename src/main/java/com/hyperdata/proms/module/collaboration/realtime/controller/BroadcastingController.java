package com.hyperdata.proms.module.collaboration.realtime.controller;

import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.security.SecurityContextHelper;
import com.hyperdata.proms.module.collaboration.realtime.dto.BroadcastingAuthRequest;
import com.hyperdata.proms.module.collaboration.realtime.service.BroadcastingAuthService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class BroadcastingController implements BroadcastingApi {

    private final BroadcastingAuthService broadcastingAuthService;

    @Override
    public Map<String, String> authorize(String socketId, String channelName) {
        CurrentUser currentUser = SecurityContextHelper.getRequiredCurrentUser();
        return broadcastingAuthService.authorize(
            currentUser, new BroadcastingAuthRequest(socketId, channelName));
    }
}
