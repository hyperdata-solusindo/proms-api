package com.hyperdata.proms.module.collaboration.realtime.service;

import com.hyperdata.proms.common.config.BroadcastingProperties;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.exception.CommonErrorCode;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.common.util.Messages;
import com.hyperdata.proms.common.validation.YaviValidator;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.collaboration.realtime.constant.BroadcastChannelPattern;
import com.hyperdata.proms.module.collaboration.realtime.constant.BroadcastChannelType;
import com.hyperdata.proms.module.collaboration.realtime.dto.BroadcastingAuthRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BroadcastingAuthService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final BroadcastingProperties properties;
    private final ChatChannelClient chatChannelClient;

    public Map<String, String> authorize(CurrentUser currentUser, BroadcastingAuthRequest request) {
        YaviValidator.validateAndThrow(BroadcastingAuthRequest.VALIDATOR, request);

        Matcher matcher = BroadcastChannelPattern.PRIVATE_CHANNEL.matcher(request.channelName());
        if (!matcher.matches()) {
            throw new BusinessException(
                CommonErrorCode.BAD_REQUEST,
                Messages.get("realtime.error.invalid_channel"),
                HttpStatus.BAD_REQUEST);
        }

        UUID channelTenantId = parseUuid(matcher.group(1));
        String channelType = matcher.group(2);
        UUID targetId = parseUuid(matcher.group(3));

        if (!currentUser.activeTenantId().equals(channelTenantId)) {
            throw forbidden();
        }

        boolean authorized = switch (channelType) {
            case BroadcastChannelType.USER -> currentUser.userId().equals(targetId);
            case BroadcastChannelType.CHAT -> chatChannelClient
                .getMembership(targetId, currentUser.userId(), currentUser.activeTenantId())
                .isMember();
            default -> false;
        };
        if (!authorized) {
            throw forbidden();
        }

        String signature = sign(request.socketId() + ":" + request.channelName());
        return Map.of("auth", properties.getKey() + ":" + signature);
    }

    private BusinessException forbidden() {
        return new BusinessException(
            CommonErrorCode.FORBIDDEN,
            Messages.get("realtime.error.forbidden"),
            HttpStatus.FORBIDDEN);
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                CommonErrorCode.BAD_REQUEST,
                Messages.get("realtime.error.invalid_channel"),
                HttpStatus.BAD_REQUEST);
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(
                properties.getSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to sign realtime channel authorization", ex);
        }
    }
}
