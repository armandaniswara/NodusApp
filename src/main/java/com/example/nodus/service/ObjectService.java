package com.example.nodus.service;

import com.example.nodus.dto.CreateObjectRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.UpdateObjectRequest;
import com.example.nodus.entity.Object;
import com.example.nodus.entity.Page;
import com.example.nodus.entity.User;
import com.example.nodus.exception.NotFoundException;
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
public class ObjectService {

    private final PageRepository pageRepository;
    private final ObjectRepository objectRepository;
    private final CurrentUserService currentUserService;

    public ObjectService(
            PageRepository pageRepository,
            ObjectRepository objectRepository,
            CurrentUserService currentUserService
    ) {
        this.pageRepository = pageRepository;
        this.objectRepository = objectRepository;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ObjectResponse> listObjects(Long pageId, int page, int size) {
        if (pageRepository.findActiveById(pageId).isEmpty()) {
            throw new NotFoundException("Page dengan id " + pageId + " tidak ditemukan");
        }
        Pageable pageable = ServiceSupport.toPageable(page, size);
        return PagedResponse.from(
                objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(pageId, pageable)
                        .map(ServiceSupport::toObjectResponse)
        );
    }

    @Transactional
    public ObjectResponse createObject(Long pageId, CreateObjectRequest request, Long userIdHeader) {
        Page page = pageRepository.findActiveByIdForUpdate(pageId)
                .orElseThrow(() -> new NotFoundException("Page dengan id " + pageId + " tidak ditemukan"));
        User currentUser = currentUserService.resolveCurrentUser(userIdHeader);
        ServiceSupport.assertBookOwner(page.getChapter().getBook(), currentUser.getId());

        int nextPosition = objectRepository.findMaxPositionByPageId(pageId) + 1;

        Object object = new Object();
        object.setPage(page);
        object.setCreatedBy(currentUser);
        object.setContentMd(request.contentMd());
        object.setPosition(nextPosition);

        Object saved = objectRepository.saveAndFlush(object);
        return ServiceSupport.toObjectResponse(saved);
    }

    @Transactional(readOnly = true)
    public ObjectResponse getObject(Long id) {
        Object object = objectRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Object dengan id " + id + " tidak ditemukan"));
        return ServiceSupport.toObjectResponse(object);
    }

    @Transactional
    public ObjectResponse updateObject(Long id, UpdateObjectRequest request, Long userId) {
        Object object = objectRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Object dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(object.getPage().getChapter().getBook(), userId);

        if (request.contentMd() != null) {
            object.setContentMd(request.contentMd());
        }

        Object saved = objectRepository.saveAndFlush(object);
        return ServiceSupport.toObjectResponse(saved);
    }

    @Transactional
    public void deleteObject(Long id, Long userId) {
        Object object = objectRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Object dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(object.getPage().getChapter().getBook(), userId);

        object.setDeletedAt(LocalDateTime.now());
        objectRepository.saveAndFlush(object);
    }

    @Transactional
    public void reorderObjects(Long pageId, ReorderRequest request, Long userId) {
        Page page = pageRepository.findActiveByIdForUpdate(pageId)
                .orElseThrow(() -> new NotFoundException("Page dengan id " + pageId + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(page.getChapter().getBook(), userId);

        List<Object> activeObjects = objectRepository.findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(pageId);
        List<Long> activeIds = activeObjects.stream().map(Object::getId).toList();
        ServiceSupport.validateReorderIds(request.ids(), activeIds, "object");

        Map<Long, Object> byId = activeObjects.stream()
                .collect(Collectors.toMap(Object::getId, Function.identity()));

        List<Long> orderedIds = request.ids();
        for (int i = 0; i < orderedIds.size(); i++) {
            byId.get(orderedIds.get(i)).setPosition(i + 1);
        }
        objectRepository.saveAll(activeObjects);
    }
}
