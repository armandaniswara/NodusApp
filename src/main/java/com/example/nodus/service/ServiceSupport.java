package com.example.nodus.service;

import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

final class ServiceSupport {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_SLUG_LENGTH = 100;

    private ServiceSupport() {
    }

    static Pageable toPageable(int page, int size) {
        if (page < 1) {
            throw new BadRequestException("page", "minimal bernilai 1", "Parameter pagination tidak valid");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size", "harus di antara 1 dan " + MAX_PAGE_SIZE, "Parameter pagination tidak valid");
        }
        return PageRequest.of(page - 1, size);
    }

    static void validateReorderIds(List<Long> requestedIds, List<Long> activeIds, String resourceName) {
        Set<Long> requestedSet = new HashSet<>(requestedIds);
        if (requestedSet.size() != requestedIds.size()) {
            throw new InvalidReorderException("Daftar ID " + resourceName + " tidak boleh mengandung duplikat");
        }
        Set<Long> activeSet = new HashSet<>(activeIds);
        if (!requestedSet.equals(activeSet)) {
            throw new InvalidReorderException(
                    "Daftar ID " + resourceName + " harus sama persis dengan seluruh item aktif pada induknya"
            );
        }
    }

    static String slugify(String input) {
        String normalized = Normalizer.normalize(input == null ? "" : input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}++", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]++", "-");
        normalized = trimHyphens(normalized);
        if (normalized.isEmpty()) {
            return "book";
        }
        if (normalized.length() > MAX_SLUG_LENGTH) {
            normalized = trimHyphens(normalized.substring(0, MAX_SLUG_LENGTH));
        }
        return normalized.isEmpty() ? "book" : normalized;
    }

    private static String trimHyphens(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '-') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '-') {
            end--;
        }
        return value.substring(start, end);
    }

    /**
     * Memastikan aktor yang sedang login adalah pemilik Buku sebelum operasi tulis dijalankan.
     */
    static void assertBookOwner(Book book, Long actorUserId) {
        if (book == null || book.getUser() == null || actorUserId == null
                || !Objects.equals(book.getUser().getId(), actorUserId)) {
            throw new ForbiddenException("Anda hanya dapat mengubah Buku milik Anda sendiri");
        }
    }

    static BookResponse toBookResponse(Book book) {
        return new BookResponse(
                book.getId(),
                book.getUser().getId(),
                book.getUser().getName(),
                book.getTitle(),
                book.getSlug(),
                book.getDescription(),
                book.getPosition(),
                book.getCreatedAt(),
                book.getUpdatedAt()
        );
    }

    static ChapterResponse toChapterResponse(Chapter chapter) {
        return new ChapterResponse(
                chapter.getId(),
                chapter.getBook().getId(),
                chapter.getCreatedBy().getId(),
                chapter.getTitle(),
                chapter.getDescription(),
                chapter.getPosition(),
                chapter.getCreatedAt(),
                chapter.getUpdatedAt()
        );
    }

    static PageResponse toPageResponse(Page page, List<ObjectResponse> objects) {
        return new PageResponse(
                page.getId(),
                page.getChapter().getId(),
                page.getCreatedBy().getId(),
                page.getTitle(),
                page.getDescription(),
                page.getPosition(),
                page.getCreatedAt(),
                page.getUpdatedAt(),
                objects
        );
    }

    static ObjectResponse toObjectResponse(Object object) {
        return new ObjectResponse(
                object.getId(),
                object.getPage().getId(),
                object.getCreatedBy().getId(),
                object.getContentMd(),
                object.getPosition(),
                object.getCreatedAt(),
                object.getUpdatedAt()
        );
    }
}
