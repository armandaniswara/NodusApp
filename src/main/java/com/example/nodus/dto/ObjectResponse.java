package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Representasi respons Object")
public record ObjectResponse(
        @Schema(description = "ID Object", example = "1000")
        Long id,

        @Schema(description = "ID Page induk", example = "100")
        Long pageId,

        @Schema(description = "ID pembuat Object", example = "1")
        Long createdBy,

        @Schema(description = "Konten Markdown", example = "## Ringkasan\nGunakan kata benda jamak pada path REST API.")
        String contentMd,

        @Schema(description = "Posisi urutan Object di dalam Page", example = "1")
        int position,

        @Schema(description = "Waktu pembuatan")
        LocalDateTime createdAt,

        @Schema(description = "Waktu pembaruan terakhir")
        LocalDateTime updatedAt
) {
}
