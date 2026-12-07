package com.example.nodus.controller;

import com.example.nodus.config.AuthInterceptor;
import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.CreateChapterRequest;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateChapterRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.service.ChapterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@Tag(name = "Chapters", description = "Operasi CRUD dan pengurutan ulang untuk Chapter")
public class ChapterController {

    private final ChapterService chapterService;

    public ChapterController(ChapterService chapterService) {
        this.chapterService = chapterService;
    }

    @GetMapping("/books/{book_id}/chapters")
    @Operation(summary = "Daftar semua Chapter", description = "Mengambil daftar Chapter aktif dalam satu Book urut berdasarkan position")
    public ResponseEntity<PagedResponse<ChapterResponse>> listChapters(
            @PathVariable("book_id") Long bookId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(chapterService.listChapters(bookId, page, size));
    }

    @PostMapping("/books/{book_id}/chapters")
    @Operation(summary = "Membuat Chapter", description = "Membuat Chapter baru di dalam Book")
    public ResponseEntity<ChapterResponse> createChapter(
            @PathVariable("book_id") Long bookId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody CreateChapterRequest request
    ) {
        ChapterResponse created = chapterService.createChapter(bookId, request, currentUser.id());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/chapters/{chapter_id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/chapters/{chapter_id}")
    @Operation(summary = "Melihat detail satu Chapter", description = "Mengambil detail Chapter aktif berdasarkan ID")
    public ResponseEntity<ChapterResponse> getChapter(@PathVariable("chapter_id") Long chapterId) {
        return ResponseEntity.ok(chapterService.getChapter(chapterId));
    }

    @PatchMapping("/chapters/{chapter_id}")
    @Operation(summary = "Mengubah Chapter", description = "Memperbarui sebagian field Chapter pada Book milik user yang login")
    public ResponseEntity<ChapterResponse> updateChapter(
            @PathVariable("chapter_id") Long chapterId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody UpdateChapterRequest request
    ) {
        return ResponseEntity.ok(chapterService.updateChapter(chapterId, request, currentUser.id()));
    }

    @DeleteMapping("/chapters/{chapter_id}")
    @Operation(summary = "Menghapus Chapter", description = "Soft delete Chapter pada Book milik user yang login beserta seluruh Page dan Object di bawahnya")
    public ResponseEntity<Void> deleteChapter(
            @PathVariable("chapter_id") Long chapterId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser
    ) {
        chapterService.deleteChapter(chapterId, currentUser.id());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/books/{book_id}/chapters/reorder")
    @Operation(summary = "Mengurutkan ulang Chapters", description = "Mengubah urutan Chapter aktif di dalam Book milik user yang login")
    public ResponseEntity<Void> reorderChapters(
            @PathVariable("book_id") Long bookId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody ReorderRequest request
    ) {
        chapterService.reorderChapters(bookId, request, currentUser.id());
        return ResponseEntity.noContent().build();
    }
}
