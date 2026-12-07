package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk membuat Page baru di dalam Chapter")
public record CreatePageRequest(
        @Schema(description = "Judul Page", example = "Konvensi Penamaan Endpoint")
        @NotBlank(message = "tidak boleh kosong")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Deskripsi singkat Page (opsional)", example = "Aturan penamaan resource dan metode HTTP")
        @Size(max = 2000, message = "maksimal 2000 karakter")
        String description
) {
    public CreatePageRequest(String title) {
        this(title, null);
    }
}
