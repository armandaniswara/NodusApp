package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk memperbarui Chapter (null = tidak diubah)")
public record UpdateChapterRequest(
        @Schema(description = "Judul Chapter baru", example = "Bab 1: Prinsip Dasar REST API")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Deskripsi Chapter baru (string kosong untuk menghapus)", example = "Panduan arsitektur dan standar API")
        @Size(max = 2000, message = "maksimal 2000 karakter")
        String description
) {
    public UpdateChapterRequest(String title) {
        this(title, null);
    }
}
