package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk memperbarui Object (null = tidak diubah)")
public record UpdateObjectRequest(
        @Schema(description = "Konten Markdown baru", example = "## Ringkasan Terbaru\nSelalu sertakan versi API pada prefix path.")
        @Size(max = 100000, message = "maksimal 100000 karakter")
        String contentMd
) {
}
