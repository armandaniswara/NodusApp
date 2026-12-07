package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@Schema(description = "Payload untuk mengurutkan ulang daftar item anak di bawah satu induk")
public record ReorderRequest(
        @Schema(description = "Daftar seluruh ID item anak aktif sesuai urutan baru", example = "[3, 1, 2]")
        @NotEmpty(message = "daftar ids tidak boleh kosong")
        List<@NotNull(message = "id tidak boleh null") Long> ids
) {
}
