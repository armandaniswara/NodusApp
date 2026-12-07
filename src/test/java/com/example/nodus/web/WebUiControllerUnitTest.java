package com.example.nodus.web;

import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.BookResponse;
import com.example.nodus.dto.ChapterResponse;
import com.example.nodus.dto.CreateBookRequest;
import com.example.nodus.dto.ObjectResponse;
import com.example.nodus.dto.PageResponse;
import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.ReorderRequest;
import com.example.nodus.dto.SearchResultResponse;
import com.example.nodus.dto.UpdateObjectRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.BadRequestException;
import com.example.nodus.exception.ForbiddenException;
import com.example.nodus.exception.NotFoundException;
import com.example.nodus.exception.SlugConflictException;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.service.AuthService;
import com.example.nodus.service.BookService;
import com.example.nodus.service.ChapterService;
import com.example.nodus.service.ObjectService;
import com.example.nodus.service.PageService;
import com.example.nodus.service.SearchService;
import jakarta.servlet.http.Cookie;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebUiControllerUnitTest {

    @Mock
    private AuthService authService;
    @Mock
    private BookService bookService;
    @Mock
    private ChapterService chapterService;
    @Mock
    private PageService pageService;
    @Mock
    private ObjectService objectService;
    @Mock
    private SearchService searchService;

    private ValidatorFactory validatorFactory;
    private WebUiController controller;

    @BeforeEach
    void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        Validator validator = validatorFactory.getValidator();
        controller = new WebUiController(
                authService,
                bookService,
                chapterService,
                pageService,
                objectService,
                searchService,
                validator
        );
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void homeAndLoginPageRedirectBasedOnSessionCookie() {
        User arman = createUser(1L, "Arman Daniswara");
        when(authService.authenticate("valid-token")).thenReturn(arman);
        when(authService.authenticate("expired")).thenThrow(new UnauthorizedException("expired"));

        assertThat(controller.home(null)).isEqualTo("redirect:/login");
        assertThat(controller.home("valid-token")).isEqualTo("redirect:/ui/books");

        Model model = new ConcurrentModel();
        assertThat(controller.loginPage("valid-token", model)).isEqualTo("redirect:/ui/books");
        assertThat(controller.loginPage("expired", model)).isEqualTo("login");
        assertThat(model.getAttribute("pageTitle")).isEqualTo("Masuk - Nodus");
    }

    @Test
    void loginSubmitValidatesInputAndSetsHttpOnlyCookieOnSuccess() {
        Model invalidModel = new ConcurrentModel();
        MockHttpServletResponse invalidResponse = new MockHttpServletResponse();
        String invalidView = controller.loginSubmit("   ", "pass", invalidResponse, invalidModel);

        assertThat(invalidView).isEqualTo("login");
        assertThat(invalidModel.getAttribute("errorMessage")).isNotNull();
        verifyNoInteractions(authService);

        Model nonEmailModel = new ConcurrentModel();
        MockHttpServletResponse nonEmailResponse = new MockHttpServletResponse();
        String nonEmailView = controller.loginSubmit("Arman Daniswara", "kmzwa8awa", nonEmailResponse, nonEmailModel);

        assertThat(nonEmailView).isEqualTo("login");
        assertThat(nonEmailModel.getAttribute("errorMessage")).isNotNull();
        verifyNoInteractions(authService);

        UserProfileResponse profile = new UserProfileResponse(1L, "Arman Daniswara", "arman@nodus.local", null, null);
        when(authService.login(any())).thenReturn(new AuthTokenResponse("tok-123", "Bearer", LocalDateTime.now().plusHours(24), profile));

        Model okModel = new ConcurrentModel();
        MockHttpServletResponse okResponse = new MockHttpServletResponse();
        String okView = controller.loginSubmit("arman@nodus.local", "kmzwa8awa", okResponse, okModel);

        assertThat(okView).isEqualTo("redirect:/ui/books");
        Cookie cookie = okResponse.getCookie(WebUiController.TOKEN_COOKIE_NAME);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isEqualTo("tok-123");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getMaxAge()).isEqualTo(86400);
    }

    @Test
    void logoutClearsCookieEvenWhenTokenBlankOrAlreadyRevoked() {
        MockHttpServletResponse blankRes = new MockHttpServletResponse();
        assertThat(controller.logout("   ", blankRes)).isEqualTo("redirect:/login");
        assertThat(blankRes.getCookie(WebUiController.TOKEN_COOKIE_NAME).getMaxAge()).isZero();
        verifyNoInteractions(authService);

        doThrow(new UnauthorizedException("revoked")).when(authService).logout("old-token");
        MockHttpServletResponse revokedRes = new MockHttpServletResponse();
        assertThat(controller.logout("old-token", revokedRes)).isEqualTo("redirect:/login");
        assertThat(revokedRes.getCookie(WebUiController.TOKEN_COOKIE_NAME).getMaxAge()).isZero();
    }

    @Test
    void listBooksSplitsOwnedAndOtherBooksAndExtractsInitialsVariants() {
        assertThat(controller.listBooks(null, 1, new ConcurrentModel())).isEqualTo("redirect:/login");

        User arman = createUser(1L, "Arman Daniswara");
        BookResponse mine1 = bookResponse(10L, 1L, "Arman Daniswara", "Book A", 1);
        BookResponse mine2 = bookResponse(11L, 1L, "Arman Daniswara", "Book B", 2);
        BookResponse other = bookResponse(20L, 2L, "Rina Kusuma", "Book Rina", 1);
        PagedResponse<BookResponse> paged = new PagedResponse<>(List.of(mine1, mine2, other), 1, 20, 3, 1);

        when(authService.authenticate("tok")).thenReturn(arman);
        when(authService.toUserProfile(arman)).thenReturn(new UserProfileResponse(1L, "Arman Daniswara", "a@b", null, null));
        when(bookService.listBooks(1L, 1, 100)).thenReturn(paged);
        when(bookService.listBooks(1L, 1, 20)).thenReturn(paged);
        when(bookService.listOwnedBooks(1L)).thenReturn(List.of(mine1, mine2));

        Model model = new ConcurrentModel();
        assertThat(controller.listBooks("tok", 1, model)).isEqualTo("books/list");
        assertThat(model.getAttribute("userInitials")).isEqualTo("AD");
        assertThat(model.getAttribute("firstOwnedBookId")).isEqualTo(10L);
        assertThat(model.getAttribute("lastOwnedBookId")).isEqualTo(11L);
        assertThat((List<?>) model.getAttribute("myBooks")).hasSize(2);
        assertThat((List<?>) model.getAttribute("otherBooks")).hasSize(1);

        // Single-word and blank profile names fall back cleanly without index errors.
        when(authService.toUserProfile(arman)).thenReturn(new UserProfileResponse(1L, "Arman", "a@b", null, null));
        Model singleModel = new ConcurrentModel();
        controller.listBooks("tok", 1, singleModel);
        assertThat(singleModel.getAttribute("userInitials")).isEqualTo("A");

        when(authService.toUserProfile(arman)).thenReturn(new UserProfileResponse(1L, "   ", "a@b", null, null));
        Model blankModel = new ConcurrentModel();
        controller.listBooks("tok", 1, blankModel);
        assertThat(blankModel.getAttribute("userInitials")).isEqualTo("U");
    }

    @Test
    void detailViewsComputeNextPositionsAndRedirectOnNotFound() {
        User arman = createUser(1L, "Arman Daniswara");
        BookResponse book = bookResponse(10L, 1L, "Arman Daniswara", "Book A", 1);
        ChapterResponse ch = new ChapterResponse(20L, 10L, 1L, "Bab 1", 3, null, null);
        ObjectResponse obj = new ObjectResponse(40L, 30L, 1L, "# MD", 2, null, null);
        PageResponse page = new PageResponse(30L, 20L, 1L, "Page 1", 1, null, null, List.of(obj));

        when(authService.authenticate("tok")).thenReturn(arman);
        when(authService.toUserProfile(arman)).thenReturn(new UserProfileResponse(1L, "Arman Daniswara", "a@b", null, null));
        when(bookService.listBooks(1L, 1, 100)).thenReturn(new PagedResponse<>(List.of(book), 1, 100, 1, 1));
        when(bookService.getBook(10L)).thenReturn(book);
        when(chapterService.listChapters(10L, 1, 50)).thenReturn(new PagedResponse<>(List.of(ch), 1, 50, 1, 1));
        when(chapterService.listChapters(10L, 1, 100)).thenReturn(new PagedResponse<>(List.of(ch), 1, 100, 1, 1));
        when(pageService.listPages(20L, 1, 100)).thenReturn(new PagedResponse<>(List.of(), 1, 100, 0, 0));

        Model bookModel = new ConcurrentModel();
        assertThat(controller.bookDetail("tok", 10L, 1, bookModel, new RedirectAttributesModelMap()))
                .isEqualTo("books/detail");
        assertThat(bookModel.getAttribute("nextChapterPos")).isEqualTo(4);
        assertThat(bookModel.getAttribute("canEdit")).isEqualTo(true);
        assertThat((List<?>) bookModel.getAttribute("sidebarChapters")).hasSize(1);
        assertThat(bookModel.getAttribute("activeChapterId")).isNull();

        when(chapterService.getChapter(20L)).thenReturn(ch);
        when(pageService.listPages(20L, 1, 50)).thenReturn(new PagedResponse<>(List.of(), 1, 50, 0, 0));
        Model chModel = new ConcurrentModel();
        assertThat(controller.chapterDetail("tok", 20L, 1, chModel, new RedirectAttributesModelMap()))
                .isEqualTo("chapters/detail");
        assertThat(chModel.getAttribute("nextPagePos")).isEqualTo(1);
        assertThat(chModel.getAttribute("activeChapterId")).isEqualTo(20L);
        assertThat((List<?>) chModel.getAttribute("sidebarChapters")).hasSize(1);

        when(pageService.getPage(30L, true)).thenReturn(page);
        Model pageModel = new ConcurrentModel();
        assertThat(controller.pageDetail("tok", 30L, pageModel, new RedirectAttributesModelMap()))
                .isEqualTo("pages/detail");
        assertThat(pageModel.getAttribute("nextObjectPos")).isEqualTo(3);
        assertThat(pageModel.getAttribute("activeChapterId")).isEqualTo(20L);
        assertThat((List<?>) pageModel.getAttribute("sidebarChapters")).hasSize(1);

        when(bookService.getBook(404L)).thenThrow(new NotFoundException("Book tidak ditemukan"));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertThat(controller.bookDetail("tok", 404L, 1, new ConcurrentModel(), flash))
                .isEqualTo("redirect:/ui/books");
        assertThat(flash.getFlashAttributes().get("errorMessage")).isEqualTo("Book tidak ditemukan");
    }

    @Test
    void moveHandlersSwapAdjacentAndSkipBoundaryOrUnknownDirection() {
        User arman = createUser(1L, "Arman Daniswara");
        BookResponse b1 = bookResponse(10L, 1L, "Arman Daniswara", "B1", 1);
        BookResponse b2 = bookResponse(11L, 1L, "Arman Daniswara", "B2", 2);
        when(authService.authenticate("tok")).thenReturn(arman);
        when(bookService.getBook(10L)).thenReturn(b1);
        when(bookService.getBook(11L)).thenReturn(b2);
        when(bookService.listOwnedBooks(1L)).thenReturn(List.of(b1, b2));

        // Boundary move (first item up) and invalid direction must not trigger reorder.
        controller.moveBook("tok", 10L, "up", new RedirectAttributesModelMap());
        controller.moveBook("tok", 11L, "down", new RedirectAttributesModelMap());
        controller.moveBook("tok", 10L, "invalid", new RedirectAttributesModelMap());
        verify(bookService, never()).reorderBooks(any(), eq(1L));

        controller.moveBook("tok", 11L, "up", new RedirectAttributesModelMap());
        verify(bookService).reorderBooks(new ReorderRequest(List.of(11L, 10L)), 1L);

        ChapterResponse c1 = new ChapterResponse(21L, 10L, 1L, "C1", 1, null, null);
        ChapterResponse c2 = new ChapterResponse(22L, 10L, 1L, "C2", 2, null, null);
        when(chapterService.listChapters(10L, 1, 100)).thenReturn(new PagedResponse<>(List.of(c1, c2), 1, 100, 2, 1));
        controller.moveChapter("tok", 10L, 21L, "down", new RedirectAttributesModelMap());
        verify(chapterService).reorderChapters(10L, new ReorderRequest(List.of(22L, 21L)), 1L);

        when(chapterService.getChapter(21L)).thenReturn(c1);
        PageResponse p1 = new PageResponse(31L, 21L, 1L, "P1", 1, null, null, null);
        PageResponse p2 = new PageResponse(32L, 21L, 1L, "P2", 2, null, null, null);
        when(pageService.listPages(21L, 1, 100)).thenReturn(new PagedResponse<>(List.of(p1, p2), 1, 100, 2, 1));
        controller.movePage("tok", 21L, 32L, "up", new RedirectAttributesModelMap());
        verify(pageService).reorderPages(21L, new ReorderRequest(List.of(32L, 31L)), 1L);

        when(pageService.getPage(31L, false)).thenReturn(p1);
        ObjectResponse o1 = new ObjectResponse(41L, 31L, 1L, "A", 1, null, null);
        ObjectResponse o2 = new ObjectResponse(42L, 31L, 1L, "B", 2, null, null);
        when(objectService.listObjects(31L, 1, 100)).thenReturn(new PagedResponse<>(List.of(o1, o2), 1, 100, 2, 1));
        controller.moveObject("tok", 31L, 41L, "down", new RedirectAttributesModelMap());
        verify(objectService).reorderObjects(31L, new ReorderRequest(List.of(42L, 41L)), 1L);
    }

    @Test
    void writeAndDeleteHandlersHandleConflictsForbiddenAndNotFoundRedirects() {
        User arman = createUser(1L, "Arman Daniswara");
        when(authService.authenticate("tok")).thenReturn(arman);

        when(bookService.createBook(any(CreateBookRequest.class), eq(1L)))
                .thenThrow(new SlugConflictException("Slug sudah dipakai"));
        RedirectAttributesModelMap slugFlash = new RedirectAttributesModelMap();
        assertThat(controller.createBook("tok", "Judul", "dup", null, slugFlash))
                .isEqualTo("redirect:/ui/books");
        assertThat(slugFlash.getFlashAttributes().get("errorMessage")).isEqualTo("Slug sudah dipakai");

        ChapterResponse ch = new ChapterResponse(20L, 10L, 1L, "Bab", 1, null, null);
        when(chapterService.getChapter(20L)).thenReturn(ch);
        assertThat(controller.deleteChapter("tok", 20L, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/books/10");

        doThrow(new ForbiddenException("bukan pemilik")).when(chapterService).deleteChapter(20L, 1L);
        RedirectAttributesModelMap forbiddenCh = new RedirectAttributesModelMap();
        assertThat(controller.deleteChapter("tok", 20L, forbiddenCh)).isEqualTo("redirect:/ui/chapters/20");
        assertThat(forbiddenCh.getFlashAttributes().get("errorMessage")).isEqualTo("bukan pemilik");

        when(chapterService.getChapter(404L)).thenThrow(new NotFoundException("hilang"));
        assertThat(controller.deleteChapter("tok", 404L, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/books");

        PageResponse pg = new PageResponse(30L, 20L, 1L, "Page", 1, null, null, null);
        when(pageService.getPage(30L, false)).thenReturn(pg);
        assertThat(controller.deletePage("tok", 30L, null, null, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/chapters/20");

        assertThat(controller.deletePage("tok", 30L, "book", 10L, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/books/10#chapter-20");

        doThrow(new ForbiddenException("ditolak")).when(pageService).deletePage(30L, 1L);
        assertThat(controller.deletePage("tok", 30L, null, null, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/pages/30");

        when(pageService.getPage(404L, false)).thenThrow(new NotFoundException("hilang"));
        assertThat(controller.deletePage("tok", 404L, null, null, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/books");

        RedirectAttributesModelMap objOk = new RedirectAttributesModelMap();
        assertThat(controller.updateObject("tok", 30L, 40L, "# Baru", null, null, objOk))
                .isEqualTo("redirect:/ui/pages/30");
        verify(objectService).updateObject(40L, new UpdateObjectRequest("# Baru"), 1L);
        assertThat(objOk.getFlashAttributes().get("successMessage")).isNotNull();

        assertThat(controller.updateObject("tok", 30L, 40L, "# Baru", "book", 10L, new RedirectAttributesModelMap()))
                .isEqualTo("redirect:/ui/books/10#page-30");

        doThrow(new ForbiddenException("ditolak")).when(objectService).deleteObject(40L, 1L);
        RedirectAttributesModelMap objErr = new RedirectAttributesModelMap();
        assertThat(controller.deleteObject("tok", 30L, 40L, null, null, objErr))
                .isEqualTo("redirect:/ui/pages/30");
        assertThat(objErr.getFlashAttributes().get("errorMessage")).isEqualTo("ditolak");
    }

    @Test
    void searchHandlesBlankQueryValidationDetailsAndHtmxFragment() {
        User arman = createUser(1L, "Arman Daniswara");
        when(authService.authenticate("tok")).thenReturn(arman);
        when(authService.toUserProfile(arman)).thenReturn(new UserProfileResponse(1L, "Arman Daniswara", "a@b", null, null));
        when(bookService.listBooks(1L, 1, 100)).thenReturn(new PagedResponse<>(List.of(), 1, 100, 0, 0));

        Model blankModel = new ConcurrentModel();
        assertThat(controller.search("tok", "   ", null, null, 1, null, blankModel))
                .isEqualTo("search/results");
        verifyNoInteractions(searchService);

        when(searchService.search("x", null, null, 1, 20))
                .thenThrow(new BadRequestException("q", "minimal 2 karakter", "Parameter pencarian tidak valid"));
        Model errModel = new ConcurrentModel();
        assertThat(controller.search("tok", "x", null, null, 1, null, errModel))
                .isEqualTo("search/results");
        assertThat(errModel.getAttribute("searchError"))
                .isEqualTo("Parameter pencarian tidak valid (minimal 2 karakter)");

        PagedResponse<SearchResultResponse> emptyResults = new PagedResponse<>(List.of(), 1, 20, 0, 0);
        when(searchService.search("PostgreSQL", "page", 10L, 1, 20)).thenReturn(emptyResults);
        Model hxModel = new ConcurrentModel();
        assertThat(controller.search("tok", "PostgreSQL", "page", 10L, 1, "true", hxModel))
                .isEqualTo("search/results :: resultsFragment");
        assertThat(hxModel.getAttribute("searchResults")).isSameAs(emptyResults);
    }

    @Test
    void dragDropReorderEndpointsEnforceAuthOwnershipAndMergePaginatedBooks() {
        ResponseEntity<Map<String, Object>> unauth = controller.reorderBooksUi(null, new ReorderRequest(List.of(1L)));
        assertThat(unauth.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        User arman = createUser(1L, "Arman Daniswara");
        when(authService.authenticate("tok")).thenReturn(arman);

        ResponseEntity<Map<String, Object>> emptyBody = controller.reorderBooksUi("tok", new ReorderRequest(List.of()));
        assertThat(emptyBody.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        BookResponse b1 = bookResponse(10L, 1L, "Arman Daniswara", "B1", 1);
        BookResponse b2 = bookResponse(11L, 1L, "Arman Daniswara", "B2", 2);
        BookResponse b3 = bookResponse(12L, 1L, "Arman Daniswara", "B3", 3);
        when(bookService.listOwnedBooks(1L)).thenReturn(List.of(b1, b2, b3));

        ResponseEntity<Map<String, Object>> mergedRes = controller.reorderBooksUi("tok", new ReorderRequest(List.of(11L, 10L)));
        assertThat(mergedRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(bookService).reorderBooks(new ReorderRequest(List.of(11L, 10L, 12L)), 1L);

        BookResponse otherBook = bookResponse(20L, 2L, "Rina Kusuma", "Rina", 1);
        when(bookService.getBook(20L)).thenReturn(otherBook);
        ResponseEntity<Map<String, Object>> forbiddenChapter = controller.reorderChaptersUi("tok", 20L, new ReorderRequest(List.of(1L)));
        assertThat(forbiddenChapter.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        when(bookService.getBook(10L)).thenReturn(b1);
        assertThat(controller.reorderChaptersUi("tok", 10L, new ReorderRequest(List.of(22L, 21L))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        verify(chapterService).reorderChapters(10L, new ReorderRequest(List.of(22L, 21L)), 1L);

        ChapterResponse ch = new ChapterResponse(21L, 10L, 1L, "C1", 1, null, null);
        when(chapterService.getChapter(21L)).thenReturn(ch);
        assertThat(controller.reorderPagesUi("tok", 21L, new ReorderRequest(List.of(32L, 31L))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        verify(pageService).reorderPages(21L, new ReorderRequest(List.of(32L, 31L)), 1L);

        PageResponse pg = new PageResponse(31L, 21L, 1L, "P1", 1, null, null, null);
        when(pageService.getPage(31L, false)).thenReturn(pg);
        assertThat(controller.reorderObjectsUi("tok", 31L, new ReorderRequest(List.of(42L, 41L))).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        verify(objectService).reorderObjects(31L, new ReorderRequest(List.of(42L, 41L)), 1L);
    }

    private User createUser(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }

    private BookResponse bookResponse(Long id, Long ownerId, String ownerName, String title, int pos) {
        return new BookResponse(id, ownerId, ownerName, title, title.toLowerCase(), null, pos, null, null);
    }
}
