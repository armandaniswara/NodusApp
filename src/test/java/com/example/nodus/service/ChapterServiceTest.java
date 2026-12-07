package com.example.nodus.service;

import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.CreateChapterRequest;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateChapterRequest;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import com.example.nodus.exception.NotFoundException;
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
class ChapterServiceTest {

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
    private ChapterService chapterService;

    @Test
    void listChaptersChecksParentBookExists() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        Chapter chapter = createChapter(20L, book, user, "Bab 1", 1);

        when(bookRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(book));
        when(chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(eq(10L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(chapter)));

        PagedResponse<ChapterResponse> result = chapterService.listChapters(10L, 1, 20);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().title()).isEqualTo("Bab 1");

        when(bookRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> chapterService.listChapters(99L, 1, 20))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createChapterLocksBookAndAssignsNextPosition() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        when(bookRepository.findActiveByIdForUpdate(10L)).thenReturn(Optional.of(book));
        when(currentUserService.resolveCurrentUser(1L)).thenReturn(user);
        when(chapterRepository.findMaxPositionByBookId(10L)).thenReturn(3);
        when(chapterRepository.saveAndFlush(any(Chapter.class))).thenAnswer(inv -> {
            Chapter c = inv.getArgument(0);
            c.setId(21L);
            return c;
        });

        ChapterResponse created = chapterService.createChapter(10L, new CreateChapterRequest("  Bab Baru  "), 1L);
        assertThat(created.id()).isEqualTo(21L);
        assertThat(created.title()).isEqualTo("Bab Baru");
        assertThat(created.position()).isEqualTo(4);

        User other = createUser(2L);
        when(currentUserService.resolveCurrentUser(2L)).thenReturn(other);
        assertThatThrownBy(() -> chapterService.createChapter(10L, new CreateChapterRequest("Bab Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getAndUpdateChapterHandleValidAndInvalidInputs() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        Chapter chapter = createChapter(20L, book, user, "Awal", 1);

        when(chapterRepository.findActiveById(20L)).thenReturn(Optional.of(chapter));
        assertThat(chapterService.getChapter(20L).title()).isEqualTo("Awal");

        when(chapterRepository.findActiveById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> chapterService.getChapter(999L)).isInstanceOf(NotFoundException.class);

        when(chapterRepository.findActiveByIdForUpdate(20L)).thenReturn(Optional.of(chapter));
        when(chapterRepository.saveAndFlush(chapter)).thenReturn(chapter);
        assertThat(chapterService.updateChapter(20L, new UpdateChapterRequest("Revisi"), 1L).title()).isEqualTo("Revisi");

        assertThatThrownBy(() -> chapterService.updateChapter(20L, new UpdateChapterRequest("Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> chapterService.updateChapter(20L, new UpdateChapterRequest("  "), 1L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteChapterCascadesToPagesAndObjects() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        Chapter chapter = createChapter(20L, book, user, "Bab", 1);
        Page page = new Page();
        page.setId(30L);
        page.setChapter(chapter);
        Object obj = new Object();
        obj.setId(40L);
        obj.setPage(page);

        when(chapterRepository.findActiveByIdForUpdate(20L)).thenReturn(Optional.of(chapter));
        assertThatThrownBy(() -> chapterService.deleteChapter(20L, 2L))
                .isInstanceOf(ForbiddenException.class);

        when(pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(20L)).thenReturn(List.of(page));
        when(objectRepository.findByPageIdInAndDeletedAtIsNull(List.of(30L))).thenReturn(List.of(obj));

        chapterService.deleteChapter(20L, 1L);

        assertThat(chapter.getDeletedAt()).isNotNull();
        assertThat(page.getDeletedAt()).isNotNull();
        assertThat(obj.getDeletedAt()).isNotNull();
        verify(objectRepository).saveAll(List.of(obj));
        verify(pageRepository).saveAll(List.of(page));
        verify(chapterRepository).saveAndFlush(chapter);
    }

    @Test
    void reorderChaptersUpdatesPositionsAndRejectsMismatchedIds() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        Chapter c1 = createChapter(1L, book, user, "C1", 1);
        Chapter c2 = createChapter(2L, book, user, "C2", 2);

        when(bookRepository.findActiveByIdForUpdate(10L)).thenReturn(Optional.of(book));
        assertThatThrownBy(() -> chapterService.reorderChapters(10L, new ReorderRequest(List.of(2L, 1L)), 2L))
                .isInstanceOf(ForbiddenException.class);

        when(chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(10L)).thenReturn(List.of(c1, c2));

        chapterService.reorderChapters(10L, new ReorderRequest(List.of(2L, 1L)), 1L);
        assertThat(c2.getPosition()).isEqualTo(1);
        assertThat(c1.getPosition()).isEqualTo(2);

        assertThatThrownBy(() -> chapterService.reorderChapters(10L, new ReorderRequest(List.of(2L, 99L)), 1L))
                .isInstanceOf(InvalidReorderException.class);
    }

    @Test
    void missingParentOrChapterThrowsNotFoundAndEmptyDeleteSkipsChildren() {
        User user = createUser(1L);
        Book book = createBook(10L, user);
        Chapter emptyChapter = createChapter(22L, book, user, "Kosong", 1);

        when(chapterRepository.findActiveByIdForUpdate(22L)).thenReturn(Optional.of(emptyChapter));
        when(pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(22L)).thenReturn(List.of());
        chapterService.deleteChapter(22L, 1L);
        assertThat(emptyChapter.getDeletedAt()).isNotNull();
        verify(pageRepository, never()).saveAll(any());
        verify(objectRepository, never()).saveAll(any());

        when(bookRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> chapterService.createChapter(404L, new CreateChapterRequest("Bab"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> chapterService.reorderChapters(404L, new ReorderRequest(List.of(1L)), 1L))
                .isInstanceOf(NotFoundException.class);

        when(chapterRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> chapterService.updateChapter(404L, new UpdateChapterRequest("Bab"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> chapterService.deleteChapter(404L, 1L))
                .isInstanceOf(NotFoundException.class);
    }

    private User createUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private Book createBook(Long id, User user) {
        Book book = new Book();
        book.setId(id);
        book.setUser(user);
        return book;
    }

    private Chapter createChapter(Long id, Book book, User user, String title, int position) {
        Chapter chapter = new Chapter();
        chapter.setId(id);
        chapter.setBook(book);
        chapter.setCreatedBy(user);
        chapter.setTitle(title);
        chapter.setPosition(position);
        chapter.setCreatedAt(LocalDateTime.now());
        chapter.setUpdatedAt(LocalDateTime.now());
        return chapter;
    }
}
