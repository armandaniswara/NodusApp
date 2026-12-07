package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk memperbarui sebagian field Book (null = tidak diubah)")
public record UpdateBookRequest(
        @Schema(description = "Judul Book baru", example = "Panduan Arsitektur Backend Edisi 2")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Slug URL unik baru", example = "panduan-arsitektur-backend-v2")
        @Pattern(regexp = "^[a-z0-9]++(?:-[a-z0-9]++)*+$", message = "format slug harus huruf kecil, angka, dan tanda hubung")
        @Size(max = 100, message = "maksimal 100 karakter")
        String slug,

        @Schema(description = "Deskripsi baru", example = "Edisi revisi untuk layanan microservice")
        @Size(max = 5000, message = "maksimal 5000 karakter")
        String description
) {
}
