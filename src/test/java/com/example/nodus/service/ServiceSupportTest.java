package com.example.nodus.service;

import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceSupportTest {

    @Test
    void toPageableConvertsOneBasedPageAndValidatesBounds() {
        Pageable first = ServiceSupport.toPageable(1, 20);
        assertThat(first.getPageNumber()).isZero();
        assertThat(first.getPageSize()).isEqualTo(20);

        Pageable max = ServiceSupport.toPageable(3, 100);
        assertThat(max.getPageNumber()).isEqualTo(2);
        assertThat(max.getPageSize()).isEqualTo(100);

        assertThatThrownBy(() -> ServiceSupport.toPageable(0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ServiceSupport.toPageable(1, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> ServiceSupport.toPageable(1, 101))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void validateReorderIdsAcceptsExactPermutationAndRejectsInvalidSets() {
        assertThatCode(() -> ServiceSupport.validateReorderIds(List.of(3L, 1L, 2L), List.of(1L, 2L, 3L), "book"))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> ServiceSupport.validateReorderIds(List.of(1L, 1L), List.of(1L, 2L), "book"))
                .isInstanceOf(InvalidReorderException.class)
                .hasMessageContaining("duplikat");

        assertThatThrownBy(() -> ServiceSupport.validateReorderIds(List.of(1L, 99L), List.of(1L, 2L), "chapter"))
                .isInstanceOf(InvalidReorderException.class)
                .hasMessageContaining("chapter");
    }

    @Test
    void slugifyNormalizesDiacriticsHandlesEmptyAndTruncatesAt100Chars() {
        assertThat(ServiceSupport.slugify("Panduan Café & REST API 2026!")).isEqualTo("panduan-cafe-rest-api-2026");
        assertThat(ServiceSupport.slugify("   ")).isEqualTo("book");
        assertThat(ServiceSupport.slugify(null)).isEqualTo("book");
        assertThat(ServiceSupport.slugify("!!!@@@###")).isEqualTo("book");

        String longInput = "a".repeat(99) + " bbbbb";
        String slug = ServiceSupport.slugify(longInput);
        assertThat(slug).hasSize(99);
        assertThat(slug).doesNotEndWith("-");
    }

    @Test
    void assertBookOwnerEnforcesOwnershipAndNullSafety() {
        User owner = new User();
        owner.setId(1L);
        Book book = new Book();
        book.setUser(owner);

        assertThatCode(() -> ServiceSupport.assertBookOwner(book, 1L))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> ServiceSupport.assertBookOwner(book, 2L))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ServiceSupport.assertBookOwner(book, null))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ServiceSupport.assertBookOwner(null, 1L))
                .isInstanceOf(ForbiddenException.class);

        Book orphanBook = new Book();
        assertThatThrownBy(() -> ServiceSupport.assertBookOwner(orphanBook, 1L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void responseMappersPopulateAllDtoFields() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 23, 10, 0);
        User user = new User();
        user.setId(1L);
        user.setName("Arman Daniswara");

        Book book = new Book();
        book.setId(10L);
        book.setUser(user);
        book.setTitle("Arsitektur");
        book.setSlug("arsitektur");
        book.setDescription("Deskripsi");
        book.setPosition(1);
        book.setCreatedAt(now);
        book.setUpdatedAt(now);

        Chapter chapter = new Chapter();
        chapter.setId(20L);
        chapter.setBook(book);
        chapter.setCreatedBy(user);
        chapter.setTitle("Bab 1");
        chapter.setPosition(1);
        chapter.setCreatedAt(now);
        chapter.setUpdatedAt(now);

        Page page = new Page();
        page.setId(30L);
        page.setChapter(chapter);
        page.setCreatedBy(user);
        page.setTitle("Halaman 1");
        page.setPosition(1);
        page.setCreatedAt(now);
        page.setUpdatedAt(now);

        Object obj = new Object();
        obj.setId(40L);
        obj.setPage(page);
        obj.setCreatedBy(user);
        obj.setContentMd("# Judul");
        obj.setPosition(1);
        obj.setCreatedAt(now);
        obj.setUpdatedAt(now);

        BookResponse bookResp = ServiceSupport.toBookResponse(book);
        assertThat(bookResp.createdBy()).isEqualTo(1L);
        assertThat(bookResp.createdByName()).isEqualTo("Arman Daniswara");
        assertThat(bookResp.slug()).isEqualTo("arsitektur");

        ChapterResponse chapterResp = ServiceSupport.toChapterResponse(chapter);
        assertThat(chapterResp.bookId()).isEqualTo(10L);
        assertThat(chapterResp.createdBy()).isEqualTo(1L);

        ObjectResponse objResp = ServiceSupport.toObjectResponse(obj);
        assertThat(objResp.pageId()).isEqualTo(30L);
        assertThat(objResp.contentMd()).isEqualTo("# Judul");

        PageResponse pageResp = ServiceSupport.toPageResponse(page, List.of(objResp));
        assertThat(pageResp.chapterId()).isEqualTo(20L);
        assertThat(pageResp.objects()).containsExactly(objResp);
    }
}
