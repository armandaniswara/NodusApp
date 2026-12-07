package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk membuat Chapter baru di dalam Book")
public record CreateChapterRequest(
        @Schema(description = "Judul Chapter", example = "Bab 1: Pengenalan REST API")
        @NotBlank(message = "tidak boleh kosong")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Deskripsi singkat Chapter (opsional)", example = "Ringkasan cakupan dan tujuan Chapter ini")
        @Size(max = 2000, message = "maksimal 2000 karakter")
        String description
) {
    public CreateChapterRequest(String title) {
        this(title, null);
    }
}
