package com.hyperdata.proms.module.identity.user.controller;

import com.hyperdata.proms.common.response.RestResponse;
import com.hyperdata.proms.module.identity.user.dto.MeResponse;
import com.hyperdata.proms.module.identity.user.dto.UpdateUserProfileRequest;
import com.hyperdata.proms.module.identity.user.dto.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "User Profile", description = "Manajemen data profil dan informasi sesi pengguna")
@RequestMapping(path = {"/api/v1/me"})
public interface UserApi {

    @Operation(
        summary = "Ambil Profil Pengguna",
        description = "Mengambil data profil dan akun pengguna yang sedang terautentikasi.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Data profil berhasil diambil"),
        @ApiResponse(
            responseCode = "401",
            description = "Tidak terautentikasi atau token tidak valid",
            content = @Content(schema = @Schema(implementation = RestResponse.class)))
    })
    @GetMapping(path = {""})
    RestResponse<MeResponse> getMe();

    @Operation(
        summary = "Ambil Profil User",
        description = "API-61. Mengambil detail profil user yang sedang login.")
    @ApiResponse(responseCode = "200", description = "Profil user berhasil diambil")
    @GetMapping(path = {"/profile"})
    RestResponse<UserProfileResponse> getProfile();

    @Operation(
        summary = "Perbarui Profil User",
        description = "API-62. Memperbarui data profil user yang sedang login.")
    @ApiResponse(responseCode = "200", description = "Profil user berhasil diperbarui")
    @PatchMapping(path = {"/profile"})
    RestResponse<UserProfileResponse> updateProfile(@RequestBody
    UpdateUserProfileRequest request);
}
