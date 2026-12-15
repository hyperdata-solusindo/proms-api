package com.hyperdata.proms.module.work.comment.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CreateCommentRequestValidationTest {

    @Test
    @DisplayName("GIVEN null or empty body WHEN validating CreateCommentRequest THEN returns violation")
    void givenNullOrEmptyBody_whenValidating_thenReturnsViolation() {
        assertThat(CreateCommentRequest.validator.validate(new CreateCommentRequest(null, "internal")).isValid())
            .isFalse();
        assertThat(CreateCommentRequest.validator.validate(new CreateCommentRequest(Map.of(), "internal")).isValid())
            .isFalse();
    }

    @Test
    @DisplayName("GIVEN invalid visibility WHEN validating CreateCommentRequest THEN returns violation")
    void givenInvalidVisibility_whenValidating_thenReturnsViolation() {
        CreateCommentRequest req = new CreateCommentRequest(Map.of("type", "doc"), "public");
        assertThat(CreateCommentRequest.validator.validate(req).isValid()).isFalse();
    }

    @Test
    @DisplayName("GIVEN valid body and null visibility WHEN validating CreateCommentRequest THEN returns valid")
    void givenValidBody_whenValidating_thenReturnsValid() {
        CreateCommentRequest req = new CreateCommentRequest(Map.of("type", "doc"), null);
        assertThat(CreateCommentRequest.validator.validate(req).isValid()).isTrue();
    }
}
