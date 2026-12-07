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
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.exception.SlugConflictException;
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
public class BookService {

    private final BookRepository bookRepository;
    private final ChapterRepository chapterRepository;
    private final PageRepository pageRepository;
    private final ObjectRepository objectRepository;
    private final CurrentUserService currentUserService;

    public BookService(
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
    public PagedResponse<BookResponse> listBooks(Long viewerUserId, int page, int size) {
        Pageable pageable = ServiceSupport.toPageable(page, size);
        return PagedResponse.from(
                bookRepository.findAllActiveOrderByOwnerFirst(viewerUserId, pageable)
                        .map(ServiceSupport::toBookResponse)
        );
    }

    @Transactional(readOnly = true)
    public List<BookResponse> listOwnedBooks(Long userId) {
        return bookRepository.findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(userId)
                .stream()
                .map(ServiceSupport::toBookResponse)
                .toList();
    }

    @Transactional
    public BookResponse createBook(CreateBookRequest request, Long userIdHeader) {
        User currentUser = currentUserService.resolveCurrentUserForUpdate(userIdHeader);
        String title = request.title().trim();
        String slug = (request.slug() != null && !request.slug().isBlank())
                ? request.slug()
                : ServiceSupport.slugify(title);

        if (bookRepository.existsBySlugAndDeletedAtIsNull(slug)) {
            throw new SlugConflictException("Slug '" + slug + "' sudah digunakan oleh Buku lain");
        }

        int nextPosition = bookRepository.findMaxPositionByUserId(currentUser.getId()) + 1;

        Book book = new Book();
        book.setUser(currentUser);
        book.setTitle(title);
        book.setSlug(slug);
        book.setDescription(request.description());
        book.setPosition(nextPosition);

        Book saved = bookRepository.saveAndFlush(book);
        return ServiceSupport.toBookResponse(saved);
    }

    @Transactional(readOnly = true)
    public BookResponse getBook(Long id) {
        Book book = bookRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NotFoundException("Buku dengan id " + id + " tidak ditemukan"));
        return ServiceSupport.toBookResponse(book);
    }

    @Transactional
    public BookResponse updateBook(Long id, UpdateBookRequest request, Long userId) {
        Book book = bookRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Buku dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(book, userId);

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new BadRequestException("title", "tidak boleh kosong", "Input tidak valid");
            }
            book.setTitle(request.title().trim());
        }

        if (request.slug() != null) {
            if (bookRepository.existsBySlugAndIdNotAndDeletedAtIsNull(request.slug(), id)) {
                throw new SlugConflictException("Slug '" + request.slug() + "' sudah digunakan oleh Buku lain");
            }
            book.setSlug(request.slug());
        }

        if (request.description() != null) {
            book.setDescription(request.description());
        }

        Book saved = bookRepository.saveAndFlush(book);
        return ServiceSupport.toBookResponse(saved);
    }

    @Transactional
    public void deleteBook(Long id, Long userId) {
        Book book = bookRepository.findActiveByIdForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Buku dengan id " + id + " tidak ditemukan"));
        ServiceSupport.assertBookOwner(book, userId);

        LocalDateTime now = LocalDateTime.now();
        book.setDeletedAt(now);

        List<Chapter> chapters = chapterRepository.findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(id);
        if (!chapters.isEmpty()) {
            chapters.forEach(c -> c.setDeletedAt(now));
            List<Long> chapterIds = chapters.stream().map(Chapter::getId).toList();
            List<Page> pages = pageRepository.findByChapterIdInAndDeletedAtIsNull(chapterIds);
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
            chapterRepository.saveAll(chapters);
        }

        bookRepository.saveAndFlush(book);
    }

    @Transactional
    public void reorderBooks(ReorderRequest request, Long userId) {
        User currentUser = currentUserService.resolveCurrentUserForUpdate(userId);
        List<Book> activeBooks = bookRepository.findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(currentUser.getId());
        List<Long> activeIds = activeBooks.stream().map(Book::getId).toList();
        ServiceSupport.validateReorderIds(request.ids(), activeIds, "book");

        Map<Long, Book> byId = activeBooks.stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));

        List<Long> orderedIds = request.ids();
        for (int i = 0; i < orderedIds.size(); i++) {
            byId.get(orderedIds.get(i)).setPosition(i + 1);
        }
        bookRepository.saveAll(activeBooks);
    }
}
