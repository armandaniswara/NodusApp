package com.example.nodus.service;

import com.example.nodus.dto.CreatePageRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdatePageRequest;
import com.example.nodus.entity.Chapter;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.NotFoundException;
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
public class PageService {

    private final ChapterRepository chapterRepository;
    private final PageRepository pageRepository;
    private final ObjectRepository objectRepository;
    private final CurrentUserService currentUserService;

    public PageService(
            ChapterRepository chapterRepository,
            PageRepository pageRepository,
            ObjectRepository objectRepository,
            CurrentUserService currentUserService
    ) {
        this.chapterRepository = chapterRepository;
        this.pageRepository = pageRepository;
        this.objectRepository = objectRepository;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<PageResponse> listPages(Long chapterId, int page, int size) {
        if (chapterRepository.findActiveById(chapterId).isEmpty()) {
            throw new NotFoundException("Chapter dengan id " + chapterId + " tidak ditemukan");
        }
        Pageable pageable = ServiceSupport.toPageable(page, size);
        return PagedResponse.from(
                pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(chapterId, pageable)
                        .map(p -> ServiceSupport.toPageResponse(p, null))
        );
    }

    @Transactional
    public PageResponse createPage(Long chapterId, CreatePageRequest request, Long userIdHeader) {
        Chapter chapter = chapterRepository.findActiveByIdForUpdate(chapterId)
                .orElseThrow(() -> new NotFoundException("Chapter dengan id " + chapterId + " tidak ditemukan"));
        User currentUser = currentUserService.resolveCurrentUser(userIdHeader);
        ServiceSupport.assertBookOwner(chapter.getBook(), currentUser.getId());

        int nextPosition = pageRepository.findMaxPositionByChapterId(chapterId) + 1;

        Page page = new Page();
        page.setChapter(chapter);
        page.setCreatedBy(currentUser);
        page.setTitle(request.title().trim());
        page.setDescription(request.description() == null || request.description().isBlank()
                ? null
                : request.description().trim());
        page.setPosition(nextPosition);

        Page saved = pageRepository.saveAndFlush(page);
        return ServiceSupport.toPageResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public PageResponse getPage(Long id, boolean includeObjects) {
        Page page = pageRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Page dengan id " + id + " tidak ditemukan"));

        List<ObjectResponse> objects = null;
        if (includeObjects) {
            objects = objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(id)
                    .stream()
                    .map(ServiceSupport::toObjectResponse)
                    .toList();
        }
        return ServiceSupport.toPageResponse(page, objects);
    }

    @Transactional
    public PageResponse updatePage(Long id, UpdatePageRequest request, Long userId) {
        Page page = pageRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Page dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(page.getChapter().getBook(), userId);

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("title", "tidak boleh kosong", "Input tidak valid");
            }
            page.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            page.setDescription(request.description().isBlank() ? null : request.description().trim());
        }

        Page saved = pageRepository.saveAndFlush(page);
        return ServiceSupport.toPageResponse(saved, null);
    }

    @Transactional
    public void deletePage(Long id, Long userId) {
        Page page = pageRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Page dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(page.getChapter().getBook(), userId);

        LocalDateTime now = LocalDateTime.now();
        page.setDeletedAt(now);

        List<Object> objects = objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(id);
        if (!objects.isEmpty()) {
            objects.forEach(o -> o.setDeletedAt(now));
            objectRepository.saveAll(objects);
        }

        pageRepository.saveAndFlush(page);
    }

    @Transactional
    public void reorderPages(Long chapterId, ReorderRequest request, Long userId) {
        Chapter chapter = chapterRepository.findActiveByIdForUpdate(chapterId)
                .orElseThrow(() -> new NotFoundException("Chapter dengan id " + chapterId + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(chapter.getBook(), userId);

        List<Page> activePages = pageRepository.findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(chapterId);
        List<Long> activeIds = activePages.stream().map(Page::getId).toList();
        ServiceSupport.validateReorderIds(request.ids(), activeIds, "page");

        Map<Long, Page> byId = activePages.stream()
                .collect(Collectors.toMap(Page::getId, Function.identity()));

        List<Long> orderedIds = request.ids();
        for (int i = 0; i < orderedIds.size(); i++) {
            byId.get(orderedIds.get(i)).setPosition(i + 1);
        }
        pageRepository.saveAll(activePages);
    }
}
