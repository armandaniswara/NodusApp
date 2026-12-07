package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Representasi respons Book")
public record BookResponse(
        @Schema(description = "ID Book", example = "1")
        Long id,

        @Schema(description = "ID pembuat Book", example = "1")
        Long createdBy,

        @Schema(description = "Nama pembuat Book", example = "Arman Daniswara")
        String createdByName,

        @Schema(description = "Judul Book", example = "Panduan Arsitektur Backend")
        String title,

        @Schema(description = "Slug unik Book", example = "panduan-arsitektur-backend")
        String slug,

        @Schema(description = "Deskripsi Book", example = "Dokumentasi lengkap desain sistem dan standar REST API")
        String description,

        @Schema(description = "Posisi urutan Book", example = "1")
        int position,

        @Schema(description = "Waktu pembuatan")
        LocalDateTime createdAt,

        @Schema(description = "Waktu pembaruan terakhir")
        LocalDateTime updatedAt
) {
}
