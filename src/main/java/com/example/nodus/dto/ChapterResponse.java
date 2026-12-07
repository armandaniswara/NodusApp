package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

@Schema(description = "Representasi respons Chapter")
public record ChapterResponse(
        @Schema(description = "ID Chapter", example = "10")
        Long id,

        @Schema(description = "ID Book induk", example = "1")
        Long bookId,

        @Schema(description = "ID pembuat Chapter", example = "1")
        Long createdBy,

        @Schema(description = "Judul Chapter", example = "Bab 1: Pengenalan REST API")
        String title,

        @Schema(description = "Deskripsi singkat Chapter", example = "Ringkasan cakupan Chapter")
        String description,

        @Schema(description = "Posisi urutan Chapter di dalam Book", example = "1")
        int position,

        @Schema(description = "Waktu pembuatan")
        LocalDateTime createdAt,

        @Schema(description = "Waktu pembaruan terakhir")
        LocalDateTime updatedAt
) {
    public ChapterResponse(
            Long id,
            Long bookId,
            Long createdBy,
            String title,
            int position,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this(id, bookId, createdBy, title, null, position, createdAt, updatedAt);
    }
}
