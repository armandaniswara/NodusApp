package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Informasi profil user yang sedang login")
public record UserProfileResponse(
        @Schema(description = "ID user", example = "1")
        Long id,

        @Schema(description = "Nama user", example = "Arman Daniswara")
        String name,

        @Schema(description = "Email user", example = "arman@nodus.local")
        String email,

        @Schema(description = "Waktu pembuatan akun")
        LocalDateTime createdAt,

        @Schema(description = "Waktu pembaruan akun")
        LocalDateTime updatedAt
) {
}
