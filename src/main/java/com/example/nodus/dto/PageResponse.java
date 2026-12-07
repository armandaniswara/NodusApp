package com.example.nodus.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Representasi respons Page")
public record PageResponse(
        @Schema(description = "ID Page", example = "100")
        Long id,

        @Schema(description = "ID Chapter induk", example = "10")
        Long chapterId,

        @Schema(description = "ID pembuat Page", example = "1")
        Long createdBy,

        @Schema(description = "Judul Page", example = "Konvensi Penamaan Endpoint")
        String title,

        @Schema(description = "Deskripsi singkat Page", example = "Aturan penamaan endpoint REST")
        String description,

        @Schema(description = "Posisi urutan Page di dalam Chapter", example = "1")
        int position,

        @Schema(description = "Waktu pembuatan")
        LocalDateTime createdAt,

        @Schema(description = "Waktu pembaruan terakhir")
        LocalDateTime updatedAt,

        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "Daftar Object milik Page (hanya diisi jika parameter include=objects diberikan)")
        List<ObjectResponse> objects
) {
    public PageResponse(
            Long id,
            Long chapterId,
            Long createdBy,
            String title,
            int position,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            List<ObjectResponse> objects
    ) {
        this(id, chapterId, createdBy, title, null, position, createdAt, updatedAt, objects);
    }
}
