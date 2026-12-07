package com.example.nodus.web;

import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.CreateBookRequest;
import com.example.nodus.dto.CreateChapterRequest;
import com.example.nodus.dto.CreateObjectRequest;
import com.example.nodus.dto.CreatePageRequest;
import com.example.nodus.dto.LoginRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.SearchResultResponse;
import com.example.nodus.dto.UpdateBookRequest;
import com.example.nodus.dto.UpdateChapterRequest;
import com.example.nodus.dto.UpdateObjectRequest;
import com.example.nodus.dto.UpdatePageRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.InvalidReorderException;
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.exception.SlugConflictException;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.service.AuthService;
import com.example.nodus.service.BookService;
import com.example.nodus.service.ChapterService;
import com.example.nodus.service.ObjectService;
import com.example.nodus.service.PageService;
import com.example.nodus.service.SearchService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Hidden
@Controller
public class WebUiController {

    public static final String TOKEN_COOKIE_NAME = "NODUS_TOKEN";
    private static final int COOKIE_MAX_AGE_SECONDS = 86400;

    private final AuthService authService;
    private final BookService bookService;
    private final ChapterService chapterService;
    private final PageService pageService;
    private final ObjectService objectService;
    private final SearchService searchService;
    private final Validator validator;

    public WebUiController(
            AuthService authService,
            BookService bookService,
            ChapterService chapterService,
            PageService pageService,
            ObjectService objectService,
            SearchService searchService,
            Validator validator
    ) {
        this.authService = authService;
        this.bookService = bookService;
        this.chapterService = chapterService;
        this.pageService = pageService;
        this.objectService = objectService;
        this.searchService = searchService;
        this.validator = validator;
    }

    public record PageSectionView(PageResponse page, List<ObjectResponse> objects) {
        public String blockLabel(ObjectResponse obj, int index) {
            if (obj == null || obj.contentMd() == null || obj.contentMd().isBlank()) {
                return "Blok Konten " + index;
            }
            for (String rawLine : obj.contentMd().split("\\R")) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("```") || line.equals("---") || line.equals("***")) {
                    continue;
                }
                line = line.replaceFirst("^#{1,6}\\s+", "")
                        .replaceFirst("^[-*+]\\s+", "")
                        .replaceFirst("^\\d+\\.\\s+", "")
                        .replaceFirst("^>\\s+", "")
                        .replace("`", "")
                        .replace("**", "")
                        .replace("__", "")
                        .trim();
                if (!line.isEmpty()) {
                    return line.length() > 48 ? line.substring(0, 45) + "..." : line;
                }
            }
            return "Blok Konten " + index;
        }
    }

    public record ChapterSectionView(ChapterResponse chapter, List<PageSectionView> pages) {}

    @GetMapping("/")
    public String home(@CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token) {
        return resolveUser(token) != null ? "redirect:/ui/books" : "redirect:/login";
    }

    @GetMapping("/ui/chapters")
    public String legacyChaptersRedirect() {
        return "redirect:/ui/books";
    }

    @GetMapping("/login")
    public String loginPage(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            Model model
    ) {
        if (resolveUser(token) != null) {
            return "redirect:/ui/books";
        }
        model.addAttribute("pageTitle", "Masuk - Nodus");
        return "login";
    }

    @PostMapping("/login")
    public String loginSubmit(
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String password,
            HttpServletResponse response,
            Model model
    ) {
        try {
            LoginRequest req = new LoginRequest(email, password);
            validateDto(req);
            AuthTokenResponse auth = authService.login(req);
            addTokenCookie(response, auth.token(), COOKIE_MAX_AGE_SECONDS);
            return "redirect:/ui/books";
        } catch (BadRequestException | UnauthorizedException ex) {
            model.addAttribute("pageTitle", "Masuk - Nodus");
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("enteredEmail", email);
            return "login";
        }
    }

    @PostMapping("/ui/logout")
    public String logout(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            HttpServletResponse response
    ) {
        if (token != null && !token.isBlank()) {
            try {
                authService.logout(token);
            } catch (UnauthorizedException ignored) {
                // Token may already be expired or revoked.
            }
        }
        addTokenCookie(response, "", 0);
        return "redirect:/login";
    }

    @GetMapping("/ui/books")
    public String listBooks(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @RequestParam(defaultValue = "1") int page,
            Model model
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        populateShell(model, user, null, "Kelola Buku - Nodus", "books");
        PagedResponse<BookResponse> booksPage = bookService.listBooks(user.getId(), page, 20);
        List<BookResponse> ownedBooks = bookService.listOwnedBooks(user.getId());
        List<BookResponse> myBooks = booksPage.items().stream().filter(b -> isBookOwner(b, user)).toList();
        List<BookResponse> otherBooks = booksPage.items().stream().filter(b -> !isBookOwner(b, user)).toList();
        model.addAttribute("booksPage", booksPage);
        model.addAttribute("myBooks", myBooks);
        model.addAttribute("otherBooks", otherBooks);
        model.addAttribute("firstOwnedBookId", ownedBooks.isEmpty() ? null : ownedBooks.getFirst().id());
        model.addAttribute("lastOwnedBookId", ownedBooks.isEmpty() ? null : ownedBooks.getLast().id());
        return "books/list";
    }

    @PostMapping("/ui/books")
    public String createBook(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String slug,
            @RequestParam(required = false) String description,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            CreateBookRequest req = new CreateBookRequest(title, blankToNull(slug), blankToNull(description));
            validateDto(req);
            BookResponse created = bookService.createBook(req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Buku '" + created.title() + "' berhasil dibuat.");
            return "redirect:/ui/books/" + created.id();
        } catch (BadRequestException | SlugConflictException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @GetMapping("/ui/books/{bookId}")
    public String bookDetail(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @RequestParam(defaultValue = "1") int page,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            BookResponse book = bookService.getBook(bookId);
            PagedResponse<ChapterResponse> chaptersPage = chapterService.listChapters(bookId, page, 50);
            int nextChapterPos = chaptersPage.items().isEmpty()
                    ? 1
                    : chaptersPage.items().getLast().position() + 1;
            List<ChapterSectionView> chapterSections = new ArrayList<>();
            for (ChapterResponse ch : chaptersPage.items()) {
                PagedResponse<PageResponse> pagesRes = pageService.listPages(ch.id(), 1, 100);
                List<PageResponse> pages = (pagesRes != null && pagesRes.items() != null) ? pagesRes.items() : List.of();
                List<PageSectionView> pageViews = new ArrayList<>();
                for (PageResponse pg : pages) {
                    PagedResponse<ObjectResponse> objectsRes = objectService.listObjects(pg.id(), 1, 100);
                    List<ObjectResponse> objects = (objectsRes != null && objectsRes.items() != null) ? objectsRes.items() : List.of();
                    pageViews.add(new PageSectionView(pg, objects));
                }
                chapterSections.add(new ChapterSectionView(ch, pageViews));
            }
            populateShell(model, user, bookId, book.title() + " - Nodus", "book");
            model.addAttribute("book", book);
            model.addAttribute("canEdit", isBookOwner(book, user));
            model.addAttribute("chaptersPage", chaptersPage);
            model.addAttribute("chapterSections", chapterSections);
            model.addAttribute("singlePageBook", true);
            model.addAttribute("nextChapterPos", nextChapterPos);
            return "books/detail";
        } catch (NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @PostMapping("/ui/books/{bookId}/update")
    public String updateBook(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String slug,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            UpdateBookRequest req = new UpdateBookRequest(blankToNull(title), blankToNull(slug), description);
            validateDto(req);
            bookService.updateBook(bookId, req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Buku berhasil diperbarui.");
        } catch (BadRequestException | ForbiddenException | SlugConflictException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("list".equals(redirectTo) || "/ui/books".equals(redirectTo)) {
            return "redirect:/ui/books";
        }
        return "redirect:/ui/books/" + bookId;
    }

    @PostMapping("/ui/books/{bookId}/delete")
    public String deleteBook(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            bookService.deleteBook(bookId, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Buku berhasil dihapus.");
        } catch (ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ui/books";
    }

    @PostMapping("/ui/books/{bookId}/move")
    public String moveBook(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @RequestParam String direction,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            assertCanEditBook(bookService.getBook(bookId), user);
            List<Long> ids = bookService.listOwnedBooks(user.getId())
                    .stream().map(BookResponse::id).collect(Collectors.toCollection(ArrayList::new));
            if (swapAdjacent(ids, bookId, direction)) {
                bookService.reorderBooks(new ReorderRequest(ids), user.getId());
            }
        } catch (BadRequestException | ForbiddenException | InvalidReorderException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ui/books";
    }

    @PostMapping("/ui/books/{bookId}/chapters")
    public String createChapter(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            CreateChapterRequest req = new CreateChapterRequest(title, description);
            validateDto(req);
            ChapterResponse created = chapterService.createChapter(bookId, req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Chapter '" + created.title() + "' berhasil dibuat.");
            if ("book".equals(redirectTo)) {
                return "redirect:/ui/books/" + bookId + "#chapter-" + created.id();
            }
            return "redirect:/ui/chapters/" + created.id();
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books/" + bookId;
        }
    }

    @GetMapping("/ui/chapters/{chapterId}")
    public String chapterDetail(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            @RequestParam(defaultValue = "1") int page,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            ChapterResponse chapter = chapterService.getChapter(chapterId);
            BookResponse book = bookService.getBook(chapter.bookId());
            PagedResponse<PageResponse> pagesPage = pageService.listPages(chapterId, page, 50);
            int nextPagePos = pagesPage.items().isEmpty()
                    ? 1
                    : pagesPage.items().getLast().position() + 1;
            List<PageSectionView> pageSections = new ArrayList<>();
            for (PageResponse pg : pagesPage.items()) {
                PagedResponse<ObjectResponse> objectsRes = objectService.listObjects(pg.id(), 1, 100);
                List<ObjectResponse> objects = (objectsRes != null && objectsRes.items() != null) ? objectsRes.items() : List.of();
                pageSections.add(new PageSectionView(pg, objects));
            }
            populateShell(model, user, book.id(), chapter.id(), chapter.title() + " - Nodus", "book");
            model.addAttribute("book", book);
            model.addAttribute("chapter", chapter);
            model.addAttribute("canEdit", isBookOwner(book, user));
            model.addAttribute("pagesPage", pagesPage);
            model.addAttribute("pageSections", pageSections);
            model.addAttribute("nextPagePos", nextPagePos);
            return "chapters/detail";
        } catch (NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @PostMapping("/ui/chapters/{chapterId}/update")
    public String updateChapter(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String redirectTo,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        Long bookId = null;
        try {
            UpdateChapterRequest req = new UpdateChapterRequest(title, description);
            validateDto(req);
            ChapterResponse updated = chapterService.updateChapter(chapterId, req, user.getId());
            bookId = updated.bookId();
            redirectAttributes.addFlashAttribute("successMessage", "Chapter berhasil diperbarui.");
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("book".equals(redirectTo)) {
            if (bookId == null) {
                try {
                    bookId = chapterService.getChapter(chapterId).bookId();
                } catch (NotFoundException ignored) {
                    return "redirect:/ui/books";
                }
            }
            return "redirect:/ui/books/" + bookId;
        }
        return "redirect:/ui/chapters/" + chapterId;
    }

    @PostMapping("/ui/chapters/{chapterId}/delete")
    public String deleteChapter(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            ChapterResponse chapter = chapterService.getChapter(chapterId);
            chapterService.deleteChapter(chapterId, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Chapter berhasil dihapus.");
            return "redirect:/ui/books/" + chapter.bookId();
        } catch (ForbiddenException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/chapters/" + chapterId;
        } catch (NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @PostMapping("/ui/books/{bookId}/chapters/{chapterId}/move")
    public String moveChapter(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @PathVariable Long chapterId,
            @RequestParam String direction,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            assertCanEditBook(bookService.getBook(bookId), user);
            List<Long> ids = chapterService.listChapters(bookId, 1, 100).items()
                    .stream().map(ChapterResponse::id).collect(Collectors.toCollection(ArrayList::new));
            if (swapAdjacent(ids, chapterId, direction)) {
                chapterService.reorderChapters(bookId, new ReorderRequest(ids), user.getId());
            }
        } catch (BadRequestException | ForbiddenException | InvalidReorderException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ui/books/" + bookId;
    }

    @PostMapping("/ui/chapters/{chapterId}/pages")
    public String createPage(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            CreatePageRequest req = new CreatePageRequest(title, description);
            validateDto(req);
            PageResponse created = pageService.createPage(chapterId, req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Page '" + created.title() + "' berhasil dibuat.");
            if ("book".equals(redirectTo)) {
                Long targetBookId = bookId != null ? bookId : chapterService.getChapter(chapterId).bookId();
                return "redirect:/ui/books/" + targetBookId + "#page-" + created.id();
            }
            if ("chapter".equals(redirectTo)) {
                return "redirect:/ui/chapters/" + chapterId + "#page-" + created.id();
            }
            return "redirect:/ui/pages/" + created.id();
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            if ("book".equals(redirectTo) && bookId != null) {
                return "redirect:/ui/books/" + bookId + "#chapter-" + chapterId;
            }
            return "redirect:/ui/chapters/" + chapterId;
        }
    }

    @GetMapping("/ui/pages/{pageId}")
    public String pageDetail(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            PageResponse page = pageService.getPage(pageId, true);
            ChapterResponse chapter = chapterService.getChapter(page.chapterId());
            BookResponse book = bookService.getBook(chapter.bookId());
            int nextObjectPos = (page.objects() == null || page.objects().isEmpty())
                    ? 1
                    : page.objects().getLast().position() + 1;
            populateShell(model, user, book.id(), chapter.id(), page.id(), page.title() + " - Nodus", "book");
            model.addAttribute("book", book);
            model.addAttribute("chapter", chapter);
            model.addAttribute("page", page);
            model.addAttribute("canEdit", isBookOwner(book, user));
            model.addAttribute("nextObjectPos", nextObjectPos);
            return "pages/detail";
        } catch (NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @PostMapping("/ui/pages/{pageId}/update")
    public String updatePage(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        Long chapterId = null;
        try {
            UpdatePageRequest req = new UpdatePageRequest(title, description);
            validateDto(req);
            PageResponse updated = pageService.updatePage(pageId, req, user.getId());
            chapterId = updated.chapterId();
            redirectAttributes.addFlashAttribute("successMessage", "Page berhasil diperbarui.");
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("book".equals(redirectTo)) {
            if (bookId != null) {
                return "redirect:/ui/books/" + bookId + "#page-" + pageId;
            }
            try {
                Long cid = chapterId != null ? chapterId : pageService.getPage(pageId, false).chapterId();
                return "redirect:/ui/books/" + chapterService.getChapter(cid).bookId() + "#page-" + pageId;
            } catch (NotFoundException ignored) {
                return "redirect:/ui/books";
            }
        }
        if ("chapter".equals(redirectTo)) {
            if (chapterId == null) {
                try {
                    chapterId = pageService.getPage(pageId, false).chapterId();
                } catch (NotFoundException ignored) {
                    return "redirect:/ui/books";
                }
            }
            return "redirect:/ui/chapters/" + chapterId;
        }
        return "redirect:/ui/pages/" + pageId;
    }

    @PostMapping("/ui/pages/{pageId}/delete")
    public String deletePage(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            PageResponse page = pageService.getPage(pageId, false);
            pageService.deletePage(pageId, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Page berhasil dihapus.");
            if ("book".equals(redirectTo) && bookId != null) {
                return "redirect:/ui/books/" + bookId + "#chapter-" + page.chapterId();
            }
            return "redirect:/ui/chapters/" + page.chapterId();
        } catch (ForbiddenException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            if ("book".equals(redirectTo) && bookId != null) {
                return "redirect:/ui/books/" + bookId;
            }
            return "redirect:/ui/pages/" + pageId;
        } catch (NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/ui/books";
        }
    }

    @PostMapping("/ui/chapters/{chapterId}/pages/{pageId}/move")
    public String movePage(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            @PathVariable Long pageId,
            @RequestParam String direction,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            assertCanEditBook(bookService.getBook(chapterService.getChapter(chapterId).bookId()), user);
            List<Long> ids = pageService.listPages(chapterId, 1, 100).items()
                    .stream().map(PageResponse::id).collect(Collectors.toCollection(ArrayList::new));
            if (swapAdjacent(ids, pageId, direction)) {
                pageService.reorderPages(chapterId, new ReorderRequest(ids), user.getId());
            }
        } catch (BadRequestException | ForbiddenException | InvalidReorderException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ui/chapters/" + chapterId;
    }

    @PostMapping("/ui/pages/{pageId}/objects")
    public String createObject(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @RequestParam(required = false) String contentMd,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            CreateObjectRequest req = new CreateObjectRequest(contentMd);
            validateDto(req);
            objectService.createObject(pageId, req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Blok konten berhasil ditambahkan.");
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("book".equals(redirectTo) && bookId != null) {
            return "redirect:/ui/books/" + bookId + "#page-" + pageId;
        }
        if ("chapter".equals(redirectTo)) {
            try {
                return "redirect:/ui/chapters/" + pageService.getPage(pageId, false).chapterId() + "#page-" + pageId;
            } catch (NotFoundException ignored) {
                return "redirect:/ui/books";
            }
        }
        return "redirect:/ui/pages/" + pageId;
    }

    @PostMapping("/ui/pages/{pageId}/objects/{objectId}/update")
    public String updateObject(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @PathVariable Long objectId,
            @RequestParam(required = false) String contentMd,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            UpdateObjectRequest req = new UpdateObjectRequest(contentMd);
            validateDto(req);
            objectService.updateObject(objectId, req, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Blok konten berhasil disimpan.");
        } catch (BadRequestException | ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("book".equals(redirectTo) && bookId != null) {
            return "redirect:/ui/books/" + bookId + "#page-" + pageId;
        }
        if ("chapter".equals(redirectTo)) {
            try {
                return "redirect:/ui/chapters/" + pageService.getPage(pageId, false).chapterId() + "#page-" + pageId;
            } catch (NotFoundException ignored) {
                return "redirect:/ui/books";
            }
        }
        return "redirect:/ui/pages/" + pageId;
    }

    @PostMapping("/ui/pages/{pageId}/objects/{objectId}/delete")
    public String deleteObject(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @PathVariable Long objectId,
            @RequestParam(required = false) String redirectTo,
            @RequestParam(required = false) Long bookId,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            objectService.deleteObject(objectId, user.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Blok konten berhasil dihapus.");
        } catch (ForbiddenException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("book".equals(redirectTo) && bookId != null) {
            return "redirect:/ui/books/" + bookId + "#page-" + pageId;
        }
        if ("chapter".equals(redirectTo)) {
            try {
                return "redirect:/ui/chapters/" + pageService.getPage(pageId, false).chapterId() + "#page-" + pageId;
            } catch (NotFoundException ignored) {
                return "redirect:/ui/books";
            }
        }
        return "redirect:/ui/pages/" + pageId;
    }

    @PostMapping("/ui/pages/{pageId}/objects/{objectId}/move")
    public String moveObject(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @PathVariable Long objectId,
            @RequestParam String direction,
            RedirectAttributes redirectAttributes
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        try {
            PageResponse page = pageService.getPage(pageId, false);
            ChapterResponse chapter = chapterService.getChapter(page.chapterId());
            assertCanEditBook(bookService.getBook(chapter.bookId()), user);
            List<Long> ids = objectService.listObjects(pageId, 1, 100).items()
                    .stream().map(ObjectResponse::id).collect(Collectors.toCollection(ArrayList::new));
            if (swapAdjacent(ids, objectId, direction)) {
                objectService.reorderObjects(pageId, new ReorderRequest(ids), user.getId());
            }
        } catch (BadRequestException | ForbiddenException | InvalidReorderException | NotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ui/pages/" + pageId;
    }

    @PostMapping("/ui/books/reorder")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reorderBooksUi(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @RequestBody(required = false) ReorderRequest request
    ) {
        return executeReorder(token, request, (user, ids) -> {
            List<Long> ownedIds = bookService.listOwnedBooks(user.getId())
                    .stream().map(BookResponse::id).toList();
            List<Long> mergedIds = mergeOrderedIds(ownedIds, ids);
            bookService.reorderBooks(new ReorderRequest(mergedIds), user.getId());
        });
    }

    @PostMapping("/ui/books/{bookId}/chapters/reorder")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reorderChaptersUi(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long bookId,
            @RequestBody(required = false) ReorderRequest request
    ) {
        return executeReorder(token, request, (user, ids) -> {
            assertCanEditBook(bookService.getBook(bookId), user);
            chapterService.reorderChapters(bookId, new ReorderRequest(ids), user.getId());
        });
    }

    @PostMapping("/ui/chapters/{chapterId}/pages/reorder")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reorderPagesUi(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long chapterId,
            @RequestBody(required = false) ReorderRequest request
    ) {
        return executeReorder(token, request, (user, ids) -> {
            assertCanEditBook(bookService.getBook(chapterService.getChapter(chapterId).bookId()), user);
            pageService.reorderPages(chapterId, new ReorderRequest(ids), user.getId());
        });
    }

    @PostMapping("/ui/pages/{pageId}/objects/reorder")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reorderObjectsUi(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @PathVariable Long pageId,
            @RequestBody(required = false) ReorderRequest request
    ) {
        return executeReorder(token, request, (user, ids) -> {
            PageResponse page = pageService.getPage(pageId, false);
            ChapterResponse chapter = chapterService.getChapter(page.chapterId());
            assertCanEditBook(bookService.getBook(chapter.bookId()), user);
            objectService.reorderObjects(pageId, new ReorderRequest(ids), user.getId());
        });
    }

    @GetMapping("/ui/search")
    public String search(
            @CookieValue(value = TOKEN_COOKIE_NAME, required = false) String token,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long bookId,
            @RequestParam(defaultValue = "1") int page,
            @RequestHeader(value = "HX-Request", required = false) String hxRequest,
            Model model
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return "redirect:/login";
        }
        populateShell(model, user, bookId, "Pencarian - Nodus", "search");
        model.addAttribute("query", q == null ? "" : q);
        model.addAttribute("selectedType", type == null ? "" : type);
        model.addAttribute("selectedBookId", bookId);

        if (q != null && !q.isBlank()) {
            try {
                PagedResponse<SearchResultResponse> results = searchService.search(q, blankToNull(type), bookId, page, 20);
                model.addAttribute("searchResults", results);
            } catch (BadRequestException ex) {
                String message = ex.getDetails() != null && !ex.getDetails().isEmpty()
                        ? ex.getMessage() + " (" + ex.getDetails().getFirst().message() + ")"
                        : ex.getMessage();
                model.addAttribute("searchError", message);
            }
        }

        if ("true".equalsIgnoreCase(hxRequest)) {
            return "search/results :: resultsFragment";
        }
        return "search/results";
    }

    private void populateShell(Model model, User user, Long activeBookId, String pageTitle, String activeNav) {
        populateShell(model, user, activeBookId, null, pageTitle, activeNav);
    }

    private void populateShell(
            Model model,
            User user,
            Long activeBookId,
            Long activeChapterId,
            String pageTitle,
            String activeNav
    ) {
        populateShell(model, user, activeBookId, activeChapterId, null, pageTitle, activeNav);
    }

    private void populateShell(
            Model model,
            User user,
            Long activeBookId,
            Long activeChapterId,
            Long activePageId,
            String pageTitle,
            String activeNav
    ) {
        UserProfileResponse profile = authService.toUserProfile(user);
        List<BookResponse> allBooks = bookService.listBooks(user.getId(), 1, 100).items();
        List<BookResponse> mySidebarBooks = allBooks.stream().filter(b -> isBookOwner(b, user)).toList();
        List<BookResponse> otherSidebarBooks = allBooks.stream().filter(b -> !isBookOwner(b, user)).toList();
        List<SidebarBookNode> mySidebarTree = buildSidebarTree(mySidebarBooks);
        List<SidebarBookNode> otherSidebarTree = buildSidebarTree(otherSidebarBooks);
        List<SidebarBookNode> allSidebarTree = new ArrayList<>(mySidebarTree.size() + otherSidebarTree.size());
        allSidebarTree.addAll(mySidebarTree);
        allSidebarTree.addAll(otherSidebarTree);
        List<ChapterResponse> sidebarChapters = List.of();
        BookResponse prevBook = null;
        BookResponse nextBook = null;
        if (activeBookId != null) {
            for (int i = 0; i < allSidebarTree.size(); i++) {
                SidebarBookNode bkNode = allSidebarTree.get(i);
                if (Objects.equals(bkNode.book().id(), activeBookId)) {
                    sidebarChapters = bkNode.chapters().stream().map(SidebarChapterNode::chapter).toList();
                    if (i > 0) {
                        prevBook = allSidebarTree.get(i - 1).book();
                    }
                    if (i + 1 < allSidebarTree.size()) {
                        nextBook = allSidebarTree.get(i + 1).book();
                    }
                    break;
                }
            }
        }
        model.addAttribute("currentUser", profile);
        model.addAttribute("userInitials", extractInitials(profile.name()));
        model.addAttribute("sidebarBooks", allBooks);
        model.addAttribute("mySidebarBooks", mySidebarBooks);
        model.addAttribute("otherSidebarBooks", otherSidebarBooks);
        model.addAttribute("mySidebarTree", mySidebarTree);
        model.addAttribute("otherSidebarTree", otherSidebarTree);
        model.addAttribute("allSidebarTree", allSidebarTree);
        model.addAttribute("sidebarChapters", sidebarChapters);
        model.addAttribute("prevBook", prevBook);
        model.addAttribute("nextBook", nextBook);
        model.addAttribute("activeBookId", activeBookId);
        model.addAttribute("activeChapterId", activeChapterId);
        model.addAttribute("activePageId", activePageId);
        model.addAttribute("activeNav", activeNav);
        model.addAttribute("pageTitle", pageTitle);
    }

    private List<SidebarBookNode> buildSidebarTree(List<BookResponse> books) {
        List<SidebarBookNode> result = new ArrayList<>();
        for (BookResponse bk : books) {
            List<SidebarChapterNode> chapterNodes = new ArrayList<>();
            try {
                PagedResponse<ChapterResponse> chaptersRes = chapterService.listChapters(bk.id(), 1, 100);
                List<ChapterResponse> chapters = (chaptersRes != null && chaptersRes.items() != null) ? chaptersRes.items() : List.of();
                for (ChapterResponse ch : chapters) {
                    List<PageResponse> pages = List.of();
                    try {
                        PagedResponse<PageResponse> pagesRes = pageService.listPages(ch.id(), 1, 100);
                        if (pagesRes != null && pagesRes.items() != null) {
                            pages = pagesRes.items();
                        }
                    } catch (NotFoundException ignored) {
                        pages = List.of();
                    }
                    chapterNodes.add(new SidebarChapterNode(ch, pages));
                }
            } catch (NotFoundException ignored) {
                chapterNodes = List.of();
            }
            result.add(new SidebarBookNode(bk, chapterNodes));
        }
        return result;
    }

    private boolean isBookOwner(BookResponse book, User user) {
        return book != null && user != null && Objects.equals(book.createdBy(), user.getId());
    }

    private void assertCanEditBook(BookResponse book, User user) {
        if (!isBookOwner(book, user)) {
            throw new ForbiddenException("Anda hanya dapat mengubah Buku milik Anda sendiri");
        }
    }

    private User resolveUser(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return authService.authenticate(token);
        } catch (UnauthorizedException ex) {
            return null;
        }
    }

    private <T> void validateDto(T dto) {
        Set<ConstraintViolation<T>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            ConstraintViolation<T> first = violations.iterator().next();
            throw new BadRequestException(
                    first.getPropertyPath().toString(),
                    first.getMessage(),
                    first.getPropertyPath() + " " + first.getMessage()
            );
        }
    }

    private boolean swapAdjacent(List<Long> ids, Long targetId, String direction) {
        int idx = ids.indexOf(targetId);
        if (idx < 0) {
            return false;
        }
        int swapIdx = "up".equalsIgnoreCase(direction) ? idx - 1 : ("down".equalsIgnoreCase(direction) ? idx + 1 : -1);
        if (swapIdx < 0 || swapIdx >= ids.size()) {
            return false;
        }
        Collections.swap(ids, idx, swapIdx);
        return true;
    }

    private void addTokenCookie(HttpServletResponse response, String value, int maxAgeSeconds) {
        Cookie cookie = new Cookie(TOKEN_COOKIE_NAME, value);
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setPath("/");
        cookie.setMaxAge(maxAgeSeconds);
        response.addCookie(cookie);
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private String extractInitials(String name) {
        if (name == null || name.isBlank()) {
            return "U";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    private ResponseEntity<Map<String, Object>> executeReorder(
            String token,
            ReorderRequest request,
            ReorderAction action
    ) {
        User user = resolveUser(token);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Sesi berakhir. Silakan login kembali."));
        }
        if (request == null || request.ids() == null || request.ids().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Daftar ID urutan wajib diisi."));
        }
        try {
            validateDto(request);
            action.apply(user, request.ids());
            return ResponseEntity.ok(Map.of("status", "ok", "ids", request.ids()));
        } catch (ForbiddenException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", ex.getMessage()));
        } catch (NotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (BadRequestException | InvalidReorderException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    // Preserves non-visible paginated book IDs in their slots while applying the dragged subset order.
    private List<Long> mergeOrderedIds(List<Long> allIds, List<Long> reorderedSubset) {
        if (reorderedSubset.size() >= allIds.size()) {
            return reorderedSubset;
        }
        Set<Long> subsetSet = new HashSet<>(reorderedSubset);
        if (subsetSet.size() != reorderedSubset.size() || !allIds.containsAll(subsetSet)) {
            return reorderedSubset;
        }
        List<Long> merged = new ArrayList<>(allIds.size());
        int subsetCursor = 0;
        for (Long id : allIds) {
            if (subsetSet.contains(id)) {
                merged.add(reorderedSubset.get(subsetCursor++));
            } else {
                merged.add(id);
            }
        }
        return merged;
    }

    public record SidebarChapterNode(ChapterResponse chapter, List<PageResponse> pages) {
    }

    public record SidebarBookNode(BookResponse book, List<SidebarChapterNode> chapters) {
    }

    @FunctionalInterface
    private interface ReorderAction {
        void apply(User user, List<Long> ids);
    }
}
