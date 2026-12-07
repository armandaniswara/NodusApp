package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Payload untuk membuat Book baru")
public record CreateBookRequest(
        @Schema(description = "Judul Book", example = "Panduan Arsitektur Backend")
        @NotBlank(message = "tidak boleh kosong")
        @Size(max = 200, message = "maksimal 200 karakter")
        String title,

        @Schema(description = "Slug URL unik (opsional, dibuat otomatis dari title jika kosong)", example = "panduan-arsitektur-backend")
        @Pattern(regexp = "^[a-z0-9]++(?:-[a-z0-9]++)*+$", message = "format slug harus huruf kecil, angka, dan tanda hubung")
        @Size(max = 100, message = "maksimal 100 karakter")
        String slug,

        @Schema(description = "Deskripsi singkat Book", example = "Dokumentasi lengkap desain sistem dan standar REST API")
        @Size(max = 5000, message = "maksimal 5000 karakter")
        String description
) {
}
