package com.example.nodus.service;

import com.example.nodus.dto.CreateObjectRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateObjectRequest;
import com.example.nodus.entity.Book;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import com.example.nodus.exception.NotFoundException;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ObjectServiceTest {

    @Mock
    private PageRepository pageRepository;
    @Mock
    private ObjectRepository objectRepository;
    @Mock
    private CurrentUserService currentUserService;

    @InjectMocks
    private ObjectService objectService;

    @Test
    void listObjectsChecksParentPageExists() {
        User user = createUser(1L);
        Page page = createPage(30L, user);
        Object obj = createObject(40L, page, user, "# Judul", 1);

        when(pageRepository.findActiveById(30L)).thenReturn(Optional.of(page));
        when(objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(eq(30L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(obj)));

        PagedResponse<ObjectResponse> result = objectService.listObjects(30L, 1, 20);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().contentMd()).isEqualTo("# Judul");

        when(pageRepository.findActiveById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> objectService.listObjects(99L, 1, 20))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void createObjectLocksPageAndAssignsNextPosition() {
        User user = createUser(1L);
        Page page = createPage(30L, user);
        when(pageRepository.findActiveByIdForUpdate(30L)).thenReturn(Optional.of(page));
        when(currentUserService.resolveCurrentUser(1L)).thenReturn(user);
        when(objectRepository.findMaxPositionByPageId(30L)).thenReturn(4);
        when(objectRepository.saveAndFlush(any(Object.class))).thenAnswer(inv -> {
            Object o = inv.getArgument(0);
            o.setId(41L);
            return o;
        });

        ObjectResponse created = objectService.createObject(30L, new CreateObjectRequest("Isi Markdown"), 1L);
        assertThat(created.id()).isEqualTo(41L);
        assertThat(created.position()).isEqualTo(5);

        User other = createUser(2L);
        when(currentUserService.resolveCurrentUser(2L)).thenReturn(other);
        assertThatThrownBy(() -> objectService.createObject(30L, new CreateObjectRequest("Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getUpdateAndDeleteObjectWorkAsExpected() {
        User user = createUser(1L);
        Page page = createPage(30L, user);
        Object obj = createObject(40L, page, user, "Awal", 1);

        when(objectRepository.findActiveById(40L)).thenReturn(Optional.of(obj));
        assertThat(objectService.getObject(40L).contentMd()).isEqualTo("Awal");

        assertThatThrownBy(() -> objectService.updateObject(40L, new UpdateObjectRequest("Ilegal"), 2L))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> objectService.deleteObject(40L, 2L))
                .isInstanceOf(ForbiddenException.class);

        when(objectRepository.saveAndFlush(obj)).thenReturn(obj);
        ObjectResponse updated = objectService.updateObject(40L, new UpdateObjectRequest("Baru"), 1L);
        assertThat(updated.contentMd()).isEqualTo("Baru");

        objectService.deleteObject(40L, 1L);
        assertThat(obj.getDeletedAt()).isNotNull();
        verify(objectRepository, times(2)).saveAndFlush(obj);

        when(objectRepository.findActiveById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> objectService.getObject(999L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void reorderObjectsUpdatesPositionsAndRejectsInvalidIds() {
        User user = createUser(1L);
        Page page = createPage(30L, user);
        Object o1 = createObject(1L, page, user, "O1", 1);
        Object o2 = createObject(2L, page, user, "O2", 2);

        when(pageRepository.findActiveByIdForUpdate(30L)).thenReturn(Optional.of(page));
        assertThatThrownBy(() -> objectService.reorderObjects(30L, new ReorderRequest(List.of(2L, 1L)), 2L))
                .isInstanceOf(ForbiddenException.class);

        when(objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(30L)).thenReturn(List.of(o1, o2));

        objectService.reorderObjects(30L, new ReorderRequest(List.of(2L, 1L)), 1L);
        assertThat(o2.getPosition()).isEqualTo(1);
        assertThat(o1.getPosition()).isEqualTo(2);

        assertThatThrownBy(() -> objectService.reorderObjects(30L, new ReorderRequest(List.of(1L, 1L)), 1L))
                .isInstanceOf(InvalidReorderException.class);
    }

    @Test
    void missingPageOrObjectThrowsNotFoundAndNullUpdatePreservesContent() {
        User user = createUser(1L);
        Page page = createPage(30L, user);
        Object obj = createObject(40L, page, user, "Konten Asli", 1);

        when(objectRepository.findActiveById(40L)).thenReturn(Optional.of(obj));
        when(objectRepository.saveAndFlush(obj)).thenReturn(obj);
        assertThat(objectService.updateObject(40L, new UpdateObjectRequest(null), 1L).contentMd())
                .isEqualTo("Konten Asli");

        when(pageRepository.findActiveByIdForUpdate(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> objectService.createObject(404L, new CreateObjectRequest("Md"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> objectService.reorderObjects(404L, new ReorderRequest(List.of(1L)), 1L))
                .isInstanceOf(NotFoundException.class);

        when(objectRepository.findActiveById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> objectService.updateObject(404L, new UpdateObjectRequest("Md"), 1L))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> objectService.deleteObject(404L, 1L))
                .isInstanceOf(NotFoundException.class);
    }

    private User createUser(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private Page createPage(Long id, User user) {
        Book book = new Book();
        book.setId(10L);
        book.setUser(user);
        Chapter chapter = new Chapter();
        chapter.setId(20L);
        chapter.setBook(book);
        chapter.setCreatedBy(user);
        Page page = new Page();
        page.setId(id);
        page.setChapter(chapter);
        page.setCreatedBy(user);
        return page;
    }

    private Object createObject(Long id, Page page, User user, String contentMd, int position) {
        Object obj = new Object();
        obj.setId(id);
        obj.setPage(page);
        obj.setCreatedBy(user);
        obj.setContentMd(contentMd);
        obj.setPosition(position);
        obj.setCreatedAt(LocalDateTime.now());
        obj.setUpdatedAt(LocalDateTime.now());
        return obj;
    }
}
