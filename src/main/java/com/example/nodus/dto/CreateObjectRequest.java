package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk membuat Object (blok konten Markdown) baru di dalam Page")
public record CreateObjectRequest(
        @Schema(description = "Konten dalam format Markdown", example = "## Ringkasan\nGunakan kata benda jamak pada path REST API.")
        @NotNull(message = "tidak boleh null")
        @Size(max = 100000, message = "maksimal 100000 karakter")
        String contentMd
) {
}
