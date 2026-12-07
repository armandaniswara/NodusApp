package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk memperbarui Page (null = tidak diubah)")
public record UpdatePageRequest(
        @Schema(description = "Judul Page baru", example = "Standar Penamaan Endpoint v2")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Deskripsi Page baru (string kosong untuk menghapus)", example = "Detail konvensi endpoint terbaru")
        @Size(max = 2000, message = "maksimal 2000 karakter")
        String description
) {
    public UpdatePageRequest(String title) {
        this(title, null);
    }
}
