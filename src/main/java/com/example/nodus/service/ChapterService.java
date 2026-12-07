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
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.repository.BookRepository;
import com.example.nodus.repository.ChapterRepository;
import com.example.nodus.repository.ObjectRepository;
import com.example.nodus.repository.PageRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ChapterService {

    private final BookRepository bookRepository;
    private final ChapterRepository chapterRepository;
    private final PageRepository pageRepository;
    private final ObjectRepository objectRepository;
    private final CurrentUserService currentUserService;

    public ChapterService(
            BookRepository bookRepository,
            ChapterRepository chapterRepository,
            PageRepository pageRepository,
            ObjectRepository objectRepository,
            CurrentUserService currentUserService
    ) {
        this.bookRepository = bookRepository;
        this.chapterRepository = chapterRepository;
        this.pageRepository = pageRepository;
        this.objectRepository = objectRepository;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ChapterResponse> listChapters(Long bookId, int page, int size) {
        if (bookRepository.findByIdAndDeletedAtIsNull(bookId).isEmpty()) {
            throw new NotFoundException("Buku dengan id " + bookId + " tidak ditemukan");
        }
        Pageable pageable = ServiceSupport.toPageable(page, size);
        return PagedResponse.from(
                chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(bookId, pageable)
                        .map(ServiceSupport::toChapterResponse)
        );
    }

    @Transactional
    public ChapterResponse createChapter(Long bookId, CreateChapterRequest request, Long userIdHeader) {
        Book book = bookRepository.findActiveByIdForUpdate(bookId)
                .orElseThrow(() -> new NotFoundException("Buku dengan id " + bookId + " tidak ditemukan"));
        User currentUser = currentUserService.resolveCurrentUser(userIdHeader);
        ServiceSupport.assertBookOwner(book, currentUser.getId());

        int nextPosition = chapterRepository.findMaxPositionByBookId(bookId) + 1;

        Chapter chapter = new Chapter();
        chapter.setBook(book);
        chapter.setCreatedBy(currentUser);
        chapter.setTitle(request.title().trim());
        chapter.setDescription(request.description() == null || request.description().isBlank()
                ? null
                : request.description().trim());
        chapter.setPosition(nextPosition);

        Chapter saved = chapterRepository.saveAndFlush(chapter);
        return ServiceSupport.toChapterResponse(saved);
    }

    @Transactional(readOnly = true)
    public ChapterResponse getChapter(Long id) {
        Chapter chapter = chapterRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Chapter dengan id " + id + " tidak ditemukan"));
        return ServiceSupport.toChapterResponse(chapter);
    }

    @Transactional
    public ChapterResponse updateChapter(Long id, UpdateChapterRequest request, Long userId) {
        Chapter chapter = chapterRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Chapter dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(chapter.getBook(), userId);

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("title", "tidak boleh kosong", "Input tidak valid");
            }
            chapter.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            chapter.setDescription(request.description().isBlank() ? null : request.description().trim());
        }

        Chapter saved = chapterRepository.saveAndFlush(chapter);
        return ServiceSupport.toChapterResponse(saved);
    }

    @Transactional
    public void deleteChapter(Long id, Long userId) {
        Chapter chapter = chapterRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Chapter dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(chapter.getBook(), userId);

        LocalDateTime now = LocalDateTime.now();
        chapter.setDeletedAt(now);

        List<Page> pages = pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(id);
        if (!pages.isEmpty()) {
            pages.forEach(p -> p.setDeletedAt(now));
            List<Long> pageIds = pages.stream().map(Page::getId).toList();
            List<Object> objects = objectRepository.findByPageIdInAndDeletedAtIsNull(pageIds);
            if (!objects.isEmpty()) {
                objects.forEach(o -> o.setDeletedAt(now));
                objectRepository.saveAll(objects);
            }
            pageRepository.saveAll(pages);
        }

        chapterRepository.saveAndFlush(chapter);
    }

    @Transactional
    public void reorderChapters(Long bookId, ReorderRequest request, Long userId) {
        Book book = bookRepository.findActiveByIdForUpdate(bookId)
                .orElseThrow(() -> new NotFoundException("Buku dengan id " + bookId + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(book, userId);

        List<Chapter> activeChapters = chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(bookId);
        List<Long> activeIds = activeChapters.stream().map(Chapter::getId).toList();
        ServiceSupport.validateReorderIds(request.ids(), activeIds, "chapter");

        Map<Long, Chapter> byId = activeChapters.stream()
                .collect(Collectors.toMap(Chapter::getId, Function.identity()));

        List<Long> orderedIds = request.ids();
        for (int i = 0; i < orderedIds.size(); i++) {
            byId.get(orderedIds.get(i)).setPosition(i + 1);
        }
        chapterRepository.saveAll(activeChapters);
    }
}
