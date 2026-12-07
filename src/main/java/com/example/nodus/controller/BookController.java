package com.example.nodus.controller;

import com.example.nodus.config.AuthInterceptor;
import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.CreateBookRequest;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateBookRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.service.BookService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/books")
@Tag(name = "Books", description = "Operasi CRUD dan pengurutan ulang untuk Book")
public class BookController {

    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @GetMapping
    @Operation(summary = "Daftar semua Book", description = "Mengambil seluruh Book aktif dari semua user dengan Book milik user login di urutan awal")
    public ResponseEntity<PagedResponse<BookResponse>> listBooks(
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(bookService.listBooks(currentUser.id(), page, size));
    }

    @PostMapping
    @Operation(summary = "Membuat Book", description = "Membuat Book baru dan mengembalikan lokasi resource yang dibuat")
    public ResponseEntity<BookResponse> createBook(
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody CreateBookRequest request
    ) {
        BookResponse created = bookService.createBook(request, currentUser.id());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{book_id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{book_id}")
    @Operation(summary = "Melihat detail Book", description = "Mengambil detail satu Book berdasarkan ID")
    public ResponseEntity<BookResponse> getBook(@PathVariable("book_id") Long bookId) {
        return ResponseEntity.ok(bookService.getBook(bookId));
    }

    @PatchMapping("/{book_id}")
    @Operation(summary = "Mengubah Book", description = "Memperbarui sebagian field Book milik user yang login (null tidak diubah)")
    public ResponseEntity<BookResponse> updateBook(
            @PathVariable("book_id") Long bookId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody UpdateBookRequest request
    ) {
        return ResponseEntity.ok(bookService.updateBook(bookId, request, currentUser.id()));
    }

    @DeleteMapping("/{book_id}")
    @Operation(summary = "Menghapus Book", description = "Soft delete Book milik user yang login beserta seluruh Chapter, Page, dan Object di bawahnya")
    public ResponseEntity<Void> deleteBook(
            @PathVariable("book_id") Long bookId,
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser
    ) {
        bookService.deleteBook(bookId, currentUser.id());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/reorder")
    @Operation(summary = "Mengurutkan ulang Book", description = "Mengubah urutan Book aktif milik user sesuai daftar ID")
    public ResponseEntity<Void> reorderBooks(
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) UserProfileResponse currentUser,
            @Valid @RequestBody ReorderRequest request
    ) {
        bookService.reorderBooks(request, currentUser.id());
        return ResponseEntity.noContent().build();
    }
}
