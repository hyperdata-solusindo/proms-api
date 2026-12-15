package com.hyperdata.proms.module.identity.user.dto;

import am.ik.yavi.builder.ValidatorBuilder;
import am.ik.yavi.core.Validator;
import com.hyperdata.proms.common.validation.YaviValidator;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Request untuk memperbarui profil user (API-62)")
public record UpdateUserProfileRequest(
    @Schema(description = "Nama lengkap", example = "Budi Santoso")
    String fullName,
    @Schema(description = "URL avatar", example = "https://cdn.example.com/avatars/budi.png")
    String avatarUrl,
    @Schema(description = "Locale bahasa", example = "id")
    String locale,
    @Schema(description = "Zona waktu", example = "Asia/Jakarta")
    String timezone) {
    private static final Validator<UpdateUserProfileRequest> VALIDATOR = ValidatorBuilder.<UpdateUserProfileRequest>of()
        .constraintOnTarget(
            req -> req.fullName() == null || (!req.fullName().isBlank() && req.fullName().length() <= 150),
            "fullName",
            "user.profile.fullName.invalid",
            "Full name must not be blank and at most 150 characters")
        .constraintOnTarget(
            req -> req.locale() == null || req.locale().length() <= 10,
            "locale",
            "user.profile.locale.invalid",
            "Locale must be at most 10 characters")
        .constraintOnTarget(
            req -> req.timezone() == null || req.timezone().length() <= 64,
            "timezone",
            "user.profile.timezone.invalid",
            "Timezone must be at most 64 characters")
        .build();

    public void validateOrThrow() {
        YaviValidator.validateAndThrow(VALIDATOR, this);
    }
}
