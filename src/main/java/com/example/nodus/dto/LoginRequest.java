package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Payload untuk login user menggunakan email")
public record LoginRequest(
        @Schema(description = "Email user", example = "arman@nodus.local")
        @NotBlank(message = "tidak boleh kosong")
        @Email(message = "format email tidak valid")
        String email,

        @Schema(description = "Password user", example = "kmzwa8awa")
        @NotBlank(message = "tidak boleh kosong")
        String password
) {
    public LoginRequest {
        if (email != null) {
            email = email.trim();
        }
    }
}
