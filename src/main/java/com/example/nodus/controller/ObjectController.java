package com.example.nodus.controller;

import com.example.nodus.config.AuthInterceptor;
import com.example.nodus.dto.CreateObjectRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateObjectRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.service.ObjectService;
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
@Tag(name = "Objects", description = "Operasi CRUD dan pengurutan ulang untuk Object")
public class ObjectController {

    private final ObjectService objectService;

    public ObjectController(ObjectService objectService) {
        this.objectService = objectService;
    }

    @GetMapping("/pages/{page_id}/objects")
    @Operation(summary = "Daftar semua Object dalam Page", description = "Mengambil daftar Object aktif dalam satu Page urut berdasarkan position")
    public ResponseEntity<PagedResponse<ObjectResponse>> listObjects(
            @PathVariable("page_id") Long pageId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(objectService.listObjects(pageId, page, size));
    }

    @PostMapping("/pages/{page_id}/objects")
    @Operation(summary = "Membuat Object", description = "Membuat blok konten Markdown baru di dalam Page")
    public ResponseEntity<ObjectResponse> createObject(
            @PathVariable("page_id") Long pageId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody CreateObjectRequest request
    ) {
        ObjectResponse created = objectService.createObject(pageId, request, currentUser.id());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/objects/{object_id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/objects/{object_id}")
    @Operation(summary = "Melihat detail satu Object", description = "Mengambil detail Object aktif berdasarkan ID")
    public ResponseEntity<ObjectResponse> getObject(@PathVariable("object_id") Long objectId) {
        return ResponseEntity.ok(objectService.getObject(objectId));
    }

    @PatchMapping("/objects/{object_id}")
    @Operation(summary = "Mengubah isi Markdown atau data lain", description = "Memperbarui sebagian field Object pada Book milik user yang login")
    public ResponseEntity<ObjectResponse> updateObject(
            @PathVariable("object_id") Long objectId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody UpdateObjectRequest request
    ) {
        return ResponseEntity.ok(objectService.updateObject(objectId, request, currentUser.id()));
    }

    @DeleteMapping("/objects/{object_id}")
    @Operation(summary = "Menghapus Object", description = "Soft delete Object pada Book milik user yang login")
    public ResponseEntity<Void> deleteObject(
            @PathVariable("object_id") Long objectId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser
    ) {
        objectService.deleteObject(objectId, currentUser.id());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/pages/{page_id}/objects/reorder")
    @Operation(summary = "Mengurutkan ulang Object", description = "Mengubah urutan Object aktif di dalam Page pada Book milik user yang login")
    public ResponseEntity<Void> reorderObjects(
            @PathVariable("page_id") Long pageId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody ReorderRequest request
    ) {
        objectService.reorderObjects(pageId, request, currentUser.id());
        return ResponseEntity.noContent().build();
    }
}
