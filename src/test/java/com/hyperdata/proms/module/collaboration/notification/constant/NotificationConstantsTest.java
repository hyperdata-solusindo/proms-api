package com.hyperdata.proms.module.collaboration.notification.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

@DisplayName("NotificationConstants & i18n Bundle Tests")
class NotificationConstantsTest {

    @Test
    @DisplayName("GIVEN NotificationType constants WHEN checking ALLOWED_TYPES THEN contains all 11 DB notification types")
    void givenNotificationTypes_whenCheckingAllowedTypes_thenContainsAllDbTypes() {
        assertThat(NotificationType.ALLOWED_TYPES).containsExactlyInAnyOrder(
            "mention", "assigned", "status", "due", "approval",
            "form", "milestone", "comment", "board_member", "feedback", "standup");
        assertThat(NotificationType.FILTER_VALUES).contains("all");
    }

    @Test
    @DisplayName("GIVEN notification i18n bundles WHEN resolving Indonesian and English keys THEN all keys exist")
    void givenNotificationI18nBundles_whenResolvingKeys_thenAllKeysExist() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames("messages/collaboration/notification");
        source.setDefaultEncoding("UTF-8");

        String[] keys = {
            "inbox.list.retrieved",
            "inbox.notification.updated",
            "inbox.read_all.success",
            "inbox.decision.approved",
            "inbox.decision.rejected",
            "inbox.error.not_found",
            "inbox.error.invalid_cursor",
            "inbox.error.patch_empty",
            "inbox.error.invalid_decision",
            "inbox.error.reason_required",
            "inbox.error.already_decided",
            "inbox.error.decision_forbidden",
            "notification.settings.retrieved",
            "notification.settings.updated",
            "notification.settings.empty_patch",
            "notification.settings.invalid_quiet_hours",
            "notification.test.sent",
            "notification.test.rate_limited"
        };
        for (String key : keys) {
            assertThat(source.getMessage(key, null, new Locale("id"))).isNotBlank();
            assertThat(source.getMessage(key, null, Locale.ENGLISH)).isNotBlank();
        }
    }
}
