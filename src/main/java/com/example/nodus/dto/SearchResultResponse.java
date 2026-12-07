package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Satu item hasil pencarian Full-Text")
public record SearchResultResponse(
        @Schema(description = "Tipe item (book, chapter, page, object)", example = "object")
        String type,

        @Schema(description = "ID item yang cocok", example = "1000")
        Long id,

        @Schema(description = "Judul item (untuk object menggunakan judul Page induk)", example = "Konvensi Penamaan Endpoint")
        String title,

        @Schema(description = "Potongan teks yang cocok dari hasil ts_headline", example = "Gunakan kata <b>benda</b> jamak pada path REST API.")
        String snippet,

        @Schema(description = "Jalur hirarki induk (Book > Chapter > Page)")
        SearchPathResponse path
) {
    public String plainSnippet() {
        return snippet == null ? "" : snippet.replace("<b>", "").replace("</b>", "");
    }
}
