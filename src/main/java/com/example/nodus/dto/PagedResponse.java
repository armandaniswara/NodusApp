package com.example.nodus.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

@Schema(description = "Pembungkus respons koleksi dengan pagination")
public record PagedResponse<T>(
        @Schema(description = "Daftar item pada halaman saat ini")
        List<T> items,

        @Schema(description = "Nomor halaman saat ini (berbasis 1)", example = "1")
        int page,

        @Schema(description = "Jumlah item per halaman", example = "20")
        int size,

        @Schema(description = "Total seluruh item", example = "42")
        long totalItems,

        @Schema(description = "Total jumlah halaman", example = "3")
        int totalPages
) {
    public static <T> PagedResponse<T> from(Page<T> springPage) {
        return new PagedResponse<>(
                springPage.getContent(),
                springPage.getNumber() + 1,
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages()
        );
    }
}
