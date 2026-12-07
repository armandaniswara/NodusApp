package com.example.nodus.controller;

import com.example.nodus.config.AuthInterceptor;
import com.example.nodus.dto.CreatePageRequest;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdatePageRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.service.PageService;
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
@Tag(name = "Pages", description = "Operasi CRUD dan pengurutan ulang untuk Page")
public class PageController {

    private final PageService pageService;

    public PageController(PageService pageService) {
        this.pageService = pageService;
    }

    @GetMapping("/chapters/{chapter_id}/pages")
    @Operation(summary = "Daftar semua Page dalam Chapter", description = "Mengambil daftar Page aktif dalam satu Chapter urut berdasarkan position")
    public ResponseEntity<PagedResponse<PageResponse>> listPages(
            @PathVariable("chapter_id") Long chapterId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(pageService.listPages(chapterId, page, size));
    }

    @PostMapping("/chapters/{chapter_id}/pages")
    @Operation(summary = "Membuat Page", description = "Membuat Page baru di dalam Chapter")
    public ResponseEntity<PageResponse> createPage(
            @PathVariable("chapter_id") Long chapterId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody CreatePageRequest request
    ) {
        PageResponse created = pageService.createPage(chapterId, request, currentUser.id());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/pages/{page_id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/pages/{page_id}")
    @Operation(summary = "Detail Page, opsional beserta Object-nya", description = "Gunakan query parameter include=objects untuk menyertakan daftar Object milik Page")
    public ResponseEntity<PageResponse> getPage(
            @PathVariable("page_id") Long pageId,
            @Parameter(description = "Isi dengan 'objects' untuk menyertakan isi Object", example = "objects")
            @RequestParam(required = false) String include
    ) {
        boolean includeObjects = false;
        if (include != null && !include.isBlank()) {
            if (!"objects".equalsIgnoreCase(include.trim())) {
                throw new BadRequestException("include", "hanya mendukung nilai 'objects'", "Parameter include tidak valid");
            }
            includeObjects = true;
        }
        return ResponseEntity.ok(pageService.getPage(pageId, includeObjects));
    }

    @PatchMapping("/pages/{page_id}")
    @Operation(summary = "Mengubah Page", description = "Memperbarui sebagian field Page pada Book milik user yang login")
    public ResponseEntity<PageResponse> updatePage(
            @PathVariable("page_id") Long pageId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody UpdatePageRequest request
    ) {
        return ResponseEntity.ok(pageService.updatePage(pageId, request, currentUser.id()));
    }

    @DeleteMapping("/pages/{page_id}")
    @Operation(summary = "Menghapus Page", description = "Soft delete Page pada Book milik user yang login beserta seluruh Object di bawahnya")
    public ResponseEntity<Void> deletePage(
            @PathVariable("page_id") Long pageId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser
    ) {
        pageService.deletePage(pageId, currentUser.id());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/chapters/{chapter_id}/pages/reorder")
    @Operation(summary = "Mengurutkan ulang Page", description = "Mengubah urutan Page aktif di dalam Chapter pada Book milik user yang login")
    public ResponseEntity<Void> reorderPages(
            @PathVariable("chapter_id") Long chapterId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody ReorderRequest request
    ) {
        pageService.reorderPages(chapterId, request, currentUser.id());
        return ResponseEntity.noContent().build();
    }
}
