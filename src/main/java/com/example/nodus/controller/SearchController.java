package com.example.nodus.controller;

import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.SearchResultResponse;
import com.example.nodus.service.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/search")
@Tag(name = "Search", description = "Pencarian Full-Text lintas Book, Chapter, Page, dan Object")
public class SearchController {

    private final SearchService searchService;

    public SearchController(SearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(
            summary = "Pencarian Full-Text",
            description = "Mencari judul (Book, Chapter, Page) dan isi Markdown (Object) menggunakan PostgreSQL Full-Text Search"
    )
    public ResponseEntity<PagedResponse<SearchResultResponse>> search(
            @Parameter(description = "Kata kunci pencarian (minimal 2 karakter)", example = "Nodus", required = true)
            @RequestParam(required = false) String q,
            @Parameter(description = "Filter tipe hasil dipisahkan koma (book, chapter, page, object)", example = "page,object")
            @RequestParam(required = false) String type,
            @Parameter(description = "Filter pencarian di dalam Book tertentu", example = "1")
            @RequestParam(required = false) Long bookId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(searchService.search(q, type, bookId, page, size));
    }
}
