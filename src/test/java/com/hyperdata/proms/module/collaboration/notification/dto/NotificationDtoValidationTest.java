package com.hyperdata.proms.module.collaboration.notification.dto;

import static org.assertj.core.api.Assertions.assertThat;

import am.ik.yavi.core.ConstraintViolations;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Notification DTO YAVI Validation Tests")
class NotificationDtoValidationTest {

    @Test
    @DisplayName("GIVEN invalid type or limit or date range WHEN validating InboxFilterRequest THEN fails")
    void givenInvalidInboxFilter_whenValidating_thenFails() {
        InboxFilterRequest invalidType = new InboxFilterRequest("invalid_type", null, null, null, null, null, null, 20);
        assertThat(InboxFilterRequest.validator().validate(invalidType).isValid()).isFalse();

        InboxFilterRequest invalidLimit = new InboxFilterRequest("all", null, null, null, null, null, null, 101);
        assertThat(InboxFilterRequest.validator().validate(invalidLimit).isValid()).isFalse();

        InboxFilterRequest invalidRange = new InboxFilterRequest(
            "all", null, null, null, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 10), null, 20);
        assertThat(InboxFilterRequest.validator().validate(invalidRange).isValid()).isFalse();
    }

    @Test
    @DisplayName("GIVEN null limit WHEN validating InboxFilterRequest THEN valid because service applies default")
    void givenNullLimit_whenValidating_thenPasses() {
        InboxFilterRequest request = new InboxFilterRequest(null, null, null, null, null, null, null, null);
        assertThat(InboxFilterRequest.validator().validate(request).isValid()).isTrue();
    }

    @Test
    @DisplayName("GIVEN empty UpdateNotificationRequest WHEN validating THEN fails; explicit Optional.empty snoozedUntil passes")
    void givenUpdateNotificationRequest_whenValidating_thenChecksPresence() {
        UpdateNotificationRequest empty = new UpdateNotificationRequest(null, null, null);
        assertThat(UpdateNotificationRequest.validator().validate(empty).isValid()).isFalse();

        UpdateNotificationRequest cancelSnooze = new UpdateNotificationRequest(null, null, Optional.empty());
        assertThat(UpdateNotificationRequest.validator().validate(cancelSnooze).isValid()).isTrue();
    }

    @Test
    @DisplayName("GIVEN DecideNotificationRequest WHEN rejected without reason or invalid decision THEN fails")
    void givenDecideNotificationRequest_whenValidating_thenEnforcesDecisionAndReason() {
        DecideNotificationRequest invalidDecision = new DecideNotificationRequest("maybe", null);
        assertThat(DecideNotificationRequest.validator().validate(invalidDecision).isValid()).isFalse();

        DecideNotificationRequest rejectedNoReason = new DecideNotificationRequest("rejected", "   ");
        assertThat(DecideNotificationRequest.validator().validate(rejectedNoReason).isValid()).isFalse();

        DecideNotificationRequest approvedNoReason = new DecideNotificationRequest("approved", null);
        assertThat(DecideNotificationRequest.validator().validate(approvedNoReason).isValid()).isTrue();
    }

    @Test
    @DisplayName("GIVEN UpdateNotificationSettingsRequest WHEN empty or invalid quietHours THEN fails")
    void givenUpdateNotificationSettingsRequest_whenValidating_thenEnforcesPatchAndQuietHours() {
        UpdateNotificationSettingsRequest empty = new UpdateNotificationSettingsRequest(null, null, null, null, null);
        assertThat(UpdateNotificationSettingsRequest.validator().validate(empty).isValid()).isFalse();

        UpdateNotificationSettingsRequest badHours = new UpdateNotificationSettingsRequest(
            null, null, null, new QuietHoursDto(true, "25:99", "07:00"), null);
        assertThat(UpdateNotificationSettingsRequest.validator().validate(badHours).isValid()).isFalse();

        UpdateNotificationSettingsRequest valid = new UpdateNotificationSettingsRequest(
            true, false, Map.of("mention", true), new QuietHoursDto(true, "22:00", "07:00"), true);
        ConstraintViolations violations = UpdateNotificationSettingsRequest.validator().validate(valid);
        assertThat(violations.isValid()).isTrue();
    }
}
