package com.hyperdata.proms.module.collaboration.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.hyperdata.proms.common.config.BroadcastingProperties;
import com.hyperdata.proms.common.exception.BusinessException;
import com.hyperdata.proms.common.security.CurrentUser;
import com.hyperdata.proms.module.chat.client.contract.ChatChannelClient;
import com.hyperdata.proms.module.chat.client.dto.ChatChannelMembershipDto;
import com.hyperdata.proms.module.collaboration.realtime.dto.BroadcastingAuthRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("BroadcastingAuthService Unit Tests")
class BroadcastingAuthServiceTest {

    private static final String KEY = "proms-test-key";
    private static final String SECRET = "proms-test-secret";

    @Mock
    private ChatChannelClient chatChannelClient;

    private BroadcastingAuthService service;
    private UUID tenantId;
    private UUID userId;
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        BroadcastingProperties properties = new BroadcastingProperties();
        properties.setKey(KEY);
        properties.setSecret(SECRET);
        service = new BroadcastingAuthService(properties, chatChannelClient);
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();
        currentUser = new CurrentUser(userId, "alex@example.com", tenantId, "member", 1L);
    }

    @Test
    @DisplayName("Given own user channel, When authorize, Then returns expected HMAC signature")
    void authorize_ownUserChannel_returnsSignature() throws Exception {
        String socketId = "123456.7890123";
        String channelName = "private-tenant." + tenantId + ".user." + userId;

        Map<String, String> result = service.authorize(
            currentUser, new BroadcastingAuthRequest(socketId, channelName));

        assertThat(result).containsOnlyKeys("auth");
        assertThat(result.get("auth")).isEqualTo(KEY + ":" + expectedSignature(socketId, channelName));
    }

    @Test
    @DisplayName("Given joined chat channel, When authorize, Then returns expected HMAC signature")
    void authorize_joinedChatChannel_returnsSignature() throws Exception {
        UUID channelId = UUID.randomUUID();
        String socketId = "123456.7890124";
        String channelName = "private-tenant." + tenantId + ".chat." + channelId;
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(true, null));

        Map<String, String> result = service.authorize(
            currentUser, new BroadcastingAuthRequest(socketId, channelName));

        assertThat(result.get("auth")).isEqualTo(KEY + ":" + expectedSignature(socketId, channelName));
    }

    @Test
    @DisplayName("Given foreign tenant channel, When authorize, Then throws FORBIDDEN")
    void authorize_foreignTenant_throwsForbidden() {
        UUID foreignTenantId = UUID.randomUUID();
        String channelName = "private-tenant." + foreignTenantId + ".user." + userId;

        assertThatThrownBy(() -> service.authorize(
            currentUser, new BroadcastingAuthRequest("123456.7890125", channelName)))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getCode())
            .isEqualTo("FORBIDDEN");
    }

    @Test
    @DisplayName("Given other user channel, When authorize, Then throws FORBIDDEN")
    void authorize_otherUser_throwsForbidden() {
        String channelName = "private-tenant." + tenantId + ".user." + UUID.randomUUID();

        assertThatThrownBy(() -> service.authorize(
            currentUser, new BroadcastingAuthRequest("123456.7890126", channelName)))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getCode())
            .isEqualTo("FORBIDDEN");
    }

    @Test
    @DisplayName("Given non-member chat channel, When authorize, Then throws FORBIDDEN")
    void authorize_nonMemberChat_throwsForbidden() {
        UUID channelId = UUID.randomUUID();
        String channelName = "private-tenant." + tenantId + ".chat." + channelId;
        when(chatChannelClient.getMembership(channelId, userId, tenantId))
            .thenReturn(new ChatChannelMembershipDto(false, Instant.now()));

        assertThatThrownBy(() -> service.authorize(
            currentUser, new BroadcastingAuthRequest("123456.7890127", channelName)))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getCode())
            .isEqualTo("FORBIDDEN");
    }

    @Test
    @DisplayName("Given malformed channel name, When authorize, Then throws BAD_REQUEST")
    void authorize_malformedChannel_throwsBadRequest() {
        assertThatThrownBy(() -> service.authorize(
            currentUser, new BroadcastingAuthRequest("123456.7890128", "public-channel")))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getCode())
            .isEqualTo("BAD_REQUEST");
    }

    private String expectedSignature(String socketId, String channelName) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of()
            .formatHex(
                mac.doFinal((socketId + ":" + channelName).getBytes(StandardCharsets.UTF_8)));
    }
}
