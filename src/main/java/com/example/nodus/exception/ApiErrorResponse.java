package com.example.nodus.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Format error standar untuk seluruh endpoint REST API Nodus")
public record ApiErrorResponse(
        @Schema(description = "Kode status HTTP", example = "400")
        int status,

        @Schema(description = "Detail informasi error")
        ErrorBody error,

        @Schema(description = "Path request yang menghasilkan error", example = "/api/v1/books")
        String path,

        @Schema(description = "Waktu terjadinya error (ISO-8601)", example = "2026-11-20T17:19:00+07:00")
        OffsetDateTime timestamp
) {

    @Schema(description = "Badan detail error")
    public record ErrorBody(
            @Schema(description = "Kode error mesin", example = "validation_failed")
            String code,

            @Schema(description = "Pesan error yang dapat dibaca manusia", example = "Input tidak valid")
            String message,

            @JsonInclude(JsonInclude.Include.NON_EMPTY)
            @Schema(description = "Daftar rincian error per field jika tersedia")
            List<FieldErrorDetail> details
    ) {
    }

    @Schema(description = "Rincian kesalahan validasi pada field tertentu")
    public record FieldErrorDetail(
            @Schema(description = "Nama field yang bermasalah", example = "title")
            String field,

            @Schema(description = "Pesan kesalahan pada field", example = "tidak boleh kosong")
            String message
    ) {
    }
}
