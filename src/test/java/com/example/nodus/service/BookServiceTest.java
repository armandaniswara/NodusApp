package com.example.nodus.service;

import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.CreateBookRequest;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateBookRequest;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.exception.SlugConflictException;
import com.example.nodus.repository.BookRepository;
import com.example.nodus.repository.ChapterRepository;
import com.example.nodus.repository.ObjectRepository;
import com.example.nodus.repository.PageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private ChapterRepository chapterRepository;
    @Mock
    private PageRepository pageRepository;
    @Mock
    private ObjectRepository objectRepository;
    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private BookService bookService;

    @Test
    void listBooksReturnsAllUsersPagedResultsAndValidatesBounds() {
        User owner = createUser(1L, "Arman Daniswara");
        User other = createUser(2L, "Rina Kusuma");
        Book myBook = createBook(10L, owner, "Book A", "book-a", 1);
        Book otherBook = createBook(11L, other, "Book B", "book-b", 1);
        when(bookRepository.findAllActiveOrderByOwnerFirst(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(myBook, otherBook)));

        PagedResponse<BookResponse> result = bookService.listBooks(1L, 1, 20);
        assertThat(result.items()).hasSize(2);
        assertThat(result.items().getFirst().slug()).isEqualTo("book-a");
        assertThat(result.items().get(1).createdByName()).isEqualTo("Rina Kusuma");

        assertThatThrownBy(() -> bookService.listBooks(1L, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> bookService.listBooks(1L, 1, 101))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void createBookGeneratesSlugAndNextPosition() {
        User user = createUser(1L);
        when(currentUserService.resolveCurrentUserForUpdate(1L)).thenReturn(user);
        when(bookRepository.existsBySlugAndDeletedAtIsNull("panduan-rest-api")).thenReturn(false);
        when(bookRepository.findMaxPositionByUserId(1L)).thenReturn(2);
        when(bookRepository.saveAndFlush(any(Book.class))).thenAnswer(inv -> {
            Book b = inv.getArgument(0);
            b.setId(15L);
            return b;
        });

        BookResponse created = bookService.createBook(
                new CreateBookRequest("Panduan REST API!", null, "Catatan"),
                1L
        );

        assertThat(created.id()).isEqualTo(15L);
        assertThat(created.slug()).isEqualTo("panduan-rest-api");
        assertThat(created.position()).isEqualTo(3);
    }

    @Test
    void createBookThrowsConflictWhenSlugExists() {
        User user = createUser(1L);
        when(currentUserService.resolveCurrentUserForUpdate(1L)).thenReturn(user);
        when(bookRepository.existsBySlugAndDeletedAtIsNull("duplikat")).thenReturn(true);

        assertThatThrownBy(() -> bookService.createBook(new CreateBookRequest("Judul", "duplikat", null), 1L))
                .isInstanceOf(SlugConflictException.class);
    }

    @Test
    void getBookThrowsNotFoundWhenMissing() {
        when(bookRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookService.getBook(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateBookAppliesPartialFieldsAndRejectsBlankOrDuplicateSlugOrNonOwner() {
        User user = createUser(1L);
        Book existing = createBook(10L, user, "Awal", "awal", 1);
        when(bookRepository.findActiveByIdForUpdate(10L)).thenReturn(Optional.of(existing));
        when(bookRepository.existsBySlugAndIdNotAndDeletedAtIsNull("baru", 10L)).thenReturn(false);
        when(bookRepository.saveAndFlush(existing)).thenReturn(existing);

        BookResponse updated = bookService.updateBook(10L, new UpdateBookRequest("Baru", "baru", null), 1L);
        assertThat(updated.title()).isEqualTo("Baru");
        assertThat(updated.slug()).isEqualTo("baru");

        assertThatThrownBy(() -> bookService.updateBook(10L, new UpdateBookRequest("Curi", null, null), 2L))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> bookService.updateBook(10L, new UpdateBookRequest("   ", null, null), 1L))
                .isInstanceOf(BadRequestException.class);

        when(bookRepository.existsBySlugAndIdNotAndDeletedAtIsNull("bentrok", 10L)).thenReturn(true);
        assertThatThrownBy(() -> bookService.updateBook(10L, new UpdateBookRequest(null, "bentrok", null), 1L))
                .isInstanceOf(SlugConflictException.class);
    }

    @Test
    void deleteBookCascadesSoftDeleteAndRejectsNonOwner() {
        User user = createUser(1L);
        Book book = createBook(10L, user, "Book", "book", 1);
        Chapter chapter = new Chapter();
        chapter.setId(20L);
        chapter.setBook(book);
        Page page = new Page();
        page.setId(30L);
        page.setChapter(chapter);
        Object obj = new Object();
        obj.setId(40L);
        obj.setPage(page);

        when(bookRepository.findActiveByIdForUpdate(10L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> bookService.deleteBook(10L, 2L))
                .isInstanceOf(ForbiddenException.class);

        when(chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(10L)).thenReturn(List.of(chapter));
        when(pageRepository.findByChapterIdInAndDeletedAtIsNull(List.of(20L))).thenReturn(List.of(page));
        when(objectRepository.findByPageIdInAndDeletedAtIsNull(List.of(30L))).thenReturn(List.of(obj));

        bookService.deleteBook(10L, 1L);

        assertThat(book.getDeletedAt()).isNotNull();
        assertThat(chapter.getDeletedAt()).isNotNull();
        assertThat(page.getDeletedAt()).isNotNull();
        assertThat(obj.getDeletedAt()).isNotNull();
        verify(objectRepository).saveAll(List.of(obj));
        verify(pageRepository).saveAll(List.of(page));
        verify(chapterRepository).saveAll(List.of(chapter));
        verify(bookRepository).saveAndFlush(book);
    }

    @Test
    void reorderBooksUpdatesPositionsAndRejectsInvalidIds() {
        User user = createUser(1L);
        Book b1 = createBook(1L, user, "One", "one", 1);
        Book b2 = createBook(2L, user, "Two", "two", 2);
        when(currentUserService.resolveCurrentUserForUpdate(1L)).thenReturn(user);
        when(bookRepository.findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(1L)).thenReturn(List.of(b1, b2));

        bookService.reorderBooks(new ReorderRequest(List.of(2L, 1L)), 1L);
        assertThat(b2.getPosition()).isEqualTo(1);
        assertThat(b1.getPosition()).isEqualTo(2);

        assertThatThrownBy(() -> bookService.reorderBooks(new ReorderRequest(List.of(1L, 1L)), 1L))
                .isInstanceOf(InvalidReorderException.class);
        assertThatThrownBy(() -> bookService.reorderBooks(new ReorderRequest(List.of(1L)), 1L))
                .isInstanceOf(InvalidReorderException.class);
    }

    @Test
    void listOwnedBooksReturnsOnlyUsersActiveBooks() {
        User owner = createUser(1L, "Arman Daniswara");
        Book b1 = createBook(10L, owner, "Book Satu", "book-satu", 1);
        Book b2 = createBook(11L, owner, "Book Dua", "book-dua", 2);
        when(bookRepository.findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(1L))
                .thenReturn(List.of(b1, b2));

        List<BookResponse> owned = bookService.listOwnedBooks(1L);

        assertThat(owned).hasSize(2);
        assertThat(owned).extracting(BookResponse::id).containsExactly(10L, 11L);
        assertThat(owned.getFirst().createdByName()).isEqualTo("Arman Daniswara");
    }

    @Test
    void createBookUsesProvidedSlugWithoutRegenerating() {
        User user = createUser(1L);
        when(currentUserService.resolveCurrentUserForUpdate(1L)).thenReturn(user);
        when(bookRepository.existsBySlugAndDeletedAtIsNull("custom-slug")).thenReturn(false);
        when(bookRepository.findMaxPositionByUserId(1L)).thenReturn(0);
        when(bookRepository.saveAndFlush(any(Book.class))).thenAnswer(inv -> {
            Book b = inv.getArgument(0);
            b.setId(21L);
            return b;
        });

        BookResponse created = bookService.createBook(
                new CreateBookRequest("  Judul Custom  ", "custom-slug", "Ringkasan"),
                1L
        );

        assertThat(created.title()).isEqualTo("Judul Custom");
        assertThat(created.slug()).isEqualTo("custom-slug");
        assertThat(created.description()).isEqualTo("Ringkasan");
        assertThat(created.position()).isEqualTo(1);
    }

    @Test
    void updateAndDeleteBookHandleDescriptionAndMissingOrEmptyBook() {
        User user = createUser(1L);
        Book book = createBook(10L, user, "Awal", "awal", 1);
        when(bookRepository.findActiveByIdForUpdate(10L)).thenReturn(Optional.of(book));
        when(bookRepository.saveAndFlush(book)).thenReturn(book);

        BookResponse updated = bookService.updateBook(10L, new UpdateBookRequest(null, null, "Deskripsi baru"), 1L);
        assertThat(updated.title()).isEqualTo("Awal");
        assertThat(updated.description()).isEqualTo("Deskripsi baru");

        when(chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(10L)).thenReturn(List.of());
        bookService.deleteBook(10L, 1L);
        assertThat(book.getDeletedAt()).isNotNull();
        verify(pageRepository, never()).saveAll(any());
        verify(objectRepository, never()).saveAll(any());

        when(bookRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bookService.updateBook(404L, new UpdateBookRequest("X", null, null), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> bookService.deleteBook(404L, 1L))
                .isInstanceOf(NotFoundException.class);
    }

    private User createUser(Long id) {
        return createUser(id, "Arman Daniswara");
    }

    private User createUser(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }

    private Book createBook(Long id, User user, String title, String slug, int position) {
        Book book = new Book();
        book.setId(id);
        book.setUser(user);
        book.setTitle(title);
        book.setSlug(slug);
        book.setPosition(position);
        book.setCreatedAt(LocalDateTime.now());
        book.setUpdatedAt(LocalDateTime.now());
        return book;
    }
}
