package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Respons berhasil login yang berisi Bearer token")
public record AuthTokenResponse(
        @Schema(description = "Token autentikasi untuk header Authorization: Bearer <token>")
        String token,

        @Schema(description = "Tipe token", example = "Bearer")
        String tokenType,

        @Schema(description = "Waktu kedaluwarsa token")
        LocalDateTime expiresAt,

        @Schema(description = "Profil user yang login")
        UserProfileResponse user
) {
}
