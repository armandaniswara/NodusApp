package com.example.nodus.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Jalur hirarki induk dari hasil pencarian")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SearchPathResponse(
        @Schema(description = "ID Book induk", example = "1")
        Long bookId,

        @Schema(description = "Judul Book induk", example = "Panduan Arsitektur Backend")
        String bookTitle,

        @Schema(description = "ID Chapter induk", example = "10")
        Long chapterId,

        @Schema(description = "Judul Chapter induk", example = "Bab 1: Pengenalan REST API")
        String chapterTitle,

        @Schema(description = "ID Page induk", example = "100")
        Long pageId,

        @Schema(description = "Judul Page induk", example = "Konvensi Penamaan Endpoint")
        String pageTitle
) {
}
