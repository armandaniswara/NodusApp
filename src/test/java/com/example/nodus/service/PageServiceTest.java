package com.example.nodus.service;

import com.example.nodus.dto.CreatePageRequest;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdatePageRequest;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import com.example.nodus.exception.NotFoundException;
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
class PageServiceTest {

    @Mock
    private ChapterRepository chapterRepository;
    @Mock
    private PageRepository pageRepository;
    @Mock
    private ObjectRepository objectRepository;
    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private PageService pageService;

    @Test
    void listPagesChecksParentChapterExists() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        Page page = createPage(30L, chapter, user, "Halaman 1", 1);

        when(chapterRepository.findActiveById(20L)).thenReturn(Optional.of(chapter));
        when(pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(eq(20L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(page)));

        PagedResponse<PageResponse> result = pageService.listPages(20L, 1, 20);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().title()).isEqualTo("Halaman 1");

        when(chapterRepository.findActiveById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pageService.listPages(99L, 1, 20))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createPageLocksChapterAndSetsNextPosition() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        when(chapterRepository.findActiveByIdForUpdate(20L)).thenReturn(Optional.of(chapter));
        when(currentUserService.resolveCurrentUser(1L)).thenReturn(user);
        when(pageRepository.findMaxPositionByChapterId(20L)).thenReturn(1);
        when(pageRepository.saveAndFlush(any(Page.class))).thenAnswer(inv -> {
            Page p = inv.getArgument(0);
            p.setId(31L);
            return p;
        });

        PageResponse created = pageService.createPage(20L, new CreatePageRequest("Halaman Baru"), 1L);
        assertThat(created.id()).isEqualTo(31L);
        assertThat(created.position()).isEqualTo(2);

        User other = createUser(2L);
        when(currentUserService.resolveCurrentUser(2L)).thenReturn(other);
        assertThatThrownBy(() -> pageService.createPage(20L, new CreatePageRequest("Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getPageSupportsOptionalIncludeObjects() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        Page page = createPage(30L, chapter, user, "Halaman 1", 1);
        Object obj = new Object();
        obj.setId(40L);
        obj.setPage(page);
        obj.setCreatedBy(user);
        obj.setContentMd("# Konten");
        obj.setPosition(1);

        when(pageRepository.findActiveById(30L)).thenReturn(Optional.of(page));
        when(objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(30L)).thenReturn(List.of(obj));

        PageResponse withoutObjects = pageService.getPage(30L, false);
        assertThat(withoutObjects.objects()).isNull();

        PageResponse withObjects = pageService.getPage(30L, true);
        assertThat(withObjects.objects()).hasSize(1);
        assertThat(withObjects.objects().getFirst().contentMd()).isEqualTo("# Konten");
    }

    @Test
    void updatePageRejectsBlankTitleAndDeleteCascadesToObjects() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        Page page = createPage(30L, chapter, user, "Awal", 1);
        Object obj = new Object();
        obj.setId(40L);
        obj.setPage(page);

        when(pageRepository.findActiveByIdForUpdate(30L)).thenReturn(Optional.of(page));
        when(pageRepository.saveAndFlush(page)).thenReturn(page);
        assertThat(pageService.updatePage(30L, new UpdatePageRequest("Diubah"), 1L).title()).isEqualTo("Diubah");

        assertThatThrownBy(() -> pageService.updatePage(30L, new UpdatePageRequest("Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> pageService.deletePage(30L, 2L))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> pageService.updatePage(30L, new UpdatePageRequest(""), 1L))
                .isInstanceOf(BadRequestException.class);

        when(objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(30L)).thenReturn(List.of(obj));
        pageService.deletePage(30L, 1L);
        assertThat(page.getDeletedAt()).isNotNull();
        assertThat(obj.getDeletedAt()).isNotNull();
        verify(objectRepository).saveAll(List.of(obj));
    }

    @Test
    void reorderPagesUpdatesPositionsAndRejectsInvalidIds() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        Page p1 = createPage(1L, chapter, user, "P1", 1);
        Page p2 = createPage(2L, chapter, user, "P2", 2);

        when(chapterRepository.findActiveByIdForUpdate(20L)).thenReturn(Optional.of(chapter));
        assertThatThrownBy(() -> pageService.reorderPages(20L, new ReorderRequest(List.of(2L, 1L)), 2L))
                .isInstanceOf(ForbiddenException.class);

        when(pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(20L)).thenReturn(List.of(p1, p2));

        pageService.reorderPages(20L, new ReorderRequest(List.of(2L, 1L)), 1L);
        assertThat(p2.getPosition()).isEqualTo(1);
        assertThat(p1.getPosition()).isEqualTo(2);

        assertThatThrownBy(() -> pageService.reorderPages(20L, new ReorderRequest(List.of(1L)), 1L))
                .isInstanceOf(InvalidReorderException.class);
    }

    @Test
    void missingChapterOrPageThrowsNotFoundAndEmptyDeleteSkipsObjects() {
        User user = createUser(1L);
        Chapter chapter = createChapter(20L, user);
        Page emptyPage = createPage(33L, chapter, user, "Halaman Kosong", 1);

        when(pageRepository.findActiveByIdForUpdate(33L)).thenReturn(Optional.of(emptyPage));
        when(objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(33L)).thenReturn(List.of());
        pageService.deletePage(33L, 1L);
        assertThat(emptyPage.getDeletedAt()).isNotNull();
        verify(objectRepository, never()).saveAll(any());

        when(pageRepository.findActiveById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pageService.getPage(404L, false))
                .isInstanceOf(NotFoundException.class);

        when(chapterRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pageService.createPage(404L, new CreatePageRequest("Halaman"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> pageService.reorderPages(404L, new ReorderRequest(List.of(1L)), 1L))
                .isInstanceOf(NotFoundException.class);

        when(pageRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> pageService.updatePage(404L, new UpdatePageRequest("Halaman"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> pageService.deletePage(404L, 1L))
                .isInstanceOf(NotFoundException.class);
    }

    private User createUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private Chapter createChapter(Long id, User user) {
        Book book = new Book();
        book.setId(10L);
        book.setUser(user);
        Chapter chapter = new Chapter();
        chapter.setId(id);
        chapter.setBook(book);
        chapter.setCreatedBy(user);
        return chapter;
    }

    private Page createPage(Long id, Chapter chapter, User user, String title, int position) {
        Page page = new Page();
        page.setId(id);
        page.setChapter(chapter);
        page.setCreatedBy(user);
        page.setTitle(title);
        page.setPosition(position);
        page.setCreatedAt(LocalDateTime.now());
        page.setUpdatedAt(LocalDateTime.now());
        return page;
    }
}
