package com.example.nodus.web;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class WebUiControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private final List<Long> createdBookIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void cleanUp() {
        for (Long bookId : createdBookIds) {
            jdbcTemplate.update("DELETE FROM books WHERE id = ?", bookId);
        }
        createdBookIds.clear();
    }

    @Test
    void lpsThemeAssetsAndCssTokensAreServedCleanly() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/nodus.css?v=33")))
                .andExpect(content().string(containsString("/js/nodus.js?v=26")))
                .andExpect(content().string(not(containsString("id=\"theme-toggle\""))))
                .andExpect(content().string(not(containsString("header-meta-link"))))
                .andExpect(content().string(containsString("id=\"main-content\"")));

        mockMvc.perform(get("/css/nodus.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--accent-gold: #ED723E")))
                .andExpect(content().string(containsString("--accent: #EA580C")))
                .andExpect(content().string(containsString("background: #222222")))
                .andExpect(content().string(containsString("--accent: #EAB308")))
                .andExpect(content().string(containsString("border-radius: 999px")))
                .andExpect(content().string(containsString("border-radius: 16px")))
                .andExpect(content().string(containsString("@keyframes protocolFadeUp")))
                .andExpect(content().string(containsString(".drag-handle")));
    }

    @Test
    void loginPageAndFullWebUiWorkflowWorkEndToEnd() throws Exception {
        // 1. Unauthenticated root redirects to /login
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // 2. Login page renders semantic email-only form
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"login-brand-title\">Login</div>")))
                .andExpect(content().string(containsString("id=\"login-email\"")))
                .andExpect(content().string(containsString("type=\"email\"")))
                .andExpect(content().string(containsString("data-toggle-password=\"login-password\"")));

        // 3a. Non-email username is rejected and stays on /login
        mockMvc.perform(post("/login")
                        .param("email", "Arman Daniswara")
                        .param("password", "kmzwa8awa"))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist(WebUiController.TOKEN_COOKIE_NAME));

        // 3b. Invalid password stays on /login with error message
        mockMvc.perform(post("/login")
                        .param("email", "arman@nodus.local")
                        .param("password", "salah"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Email atau password salah")));

        // 4. Valid email login sets HTTP-only cookie and redirects to /ui/books
        MvcResult loginRes = mockMvc.perform(post("/login")
                        .param("email", "arman@nodus.local")
                        .param("password", "kmzwa8awa"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andExpect(cookie().exists(WebUiController.TOKEN_COOKIE_NAME))
                .andReturn();

        Cookie sessionCookie = loginRes.getResponse().getCookie(WebUiController.TOKEN_COOKIE_NAME);
        assertThat(sessionCookie).isNotNull();

        // Legacy /ui/chapters redirects to /ui/books
        mockMvc.perform(get("/ui/chapters").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"));

        // 5. Blank book title triggers error flash attribute
        mockMvc.perform(post("/ui/books").cookie(sessionCookie).param("title", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andExpect(flash().attributeExists("errorMessage"));

        // 6. Create two books and verify detail + move
        MvcResult createBk1 = mockMvc.perform(post("/ui/books")
                        .cookie(sessionCookie)
                        .param("title", "Web UI Book Satu")
                        .param("slug", "web-ui-book-satu")
                        .param("description", "Deskripsi book UI"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long bk1Id = extractTrailingId(createBk1.getResponse().getRedirectedUrl());
        createdBookIds.add(bk1Id);

        MvcResult createBk2 = mockMvc.perform(post("/ui/books")
                        .cookie(sessionCookie)
                        .param("title", "Web UI Book Dua")
                        .param("slug", "web-ui-book-dua"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long bk2Id = extractTrailingId(createBk2.getResponse().getRedirectedUrl());
        createdBookIds.add(bk2Id);

        mockMvc.perform(get("/ui/books").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kelola Buku")))
                .andExpect(content().string(containsString("Web UI Book Satu")))
                .andExpect(content().string(containsString("book-edit-panel-" + bk1Id)))
                .andExpect(content().string(containsString("name=\"redirectTo\" value=\"list\"")))
                .andExpect(content().string(not(containsString("Book Terindeks"))))
                .andExpect(content().string(not(containsString("Seret kartu untuk mengubah urutan"))))
                .andExpect(content().string(not(containsString("Spesifikasi Pengurutan Katalog"))))
                .andExpect(content().string(not(containsString("tree-count-badge"))))
                .andExpect(content().string(not(containsString("id=\"theme-toggle\""))))
                .andExpect(content().string(not(containsString("header-meta-link"))))
                .andExpect(content().string(containsString(">Update</button>")))
                .andExpect(content().string(containsString("data-sortable-list")))
                .andExpect(content().string(containsString("/ui/books/reorder")));

        mockMvc.perform(post("/ui/books/reorder")
                        .cookie(sessionCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + bk2Id + "," + bk1Id + "]}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"status\":\"ok\"")));

        mockMvc.perform(post("/ui/books/" + bk2Id + "/move").cookie(sessionCookie).param("direction", "up"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"));

        mockMvc.perform(post("/ui/books/" + bk1Id + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Web UI Book Satu Dari Kelola")
                        .param("slug", "web-ui-book-satu")
                        .param("description", "Deskripsi dari Kelola Book")
                        .param("redirectTo", "list"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andExpect(flash().attributeExists("successMessage"));

        mockMvc.perform(get("/ui/books").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Web UI Book Satu Dari Kelola")));

        mockMvc.perform(post("/ui/books/" + bk1Id + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Web UI Book Satu Revisi")
                        .param("slug", "web-ui-book-satu")
                        .param("description", "Deskripsi revisi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bk1Id));

        mockMvc.perform(get("/ui/books/" + bk1Id).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Web UI Book Satu Revisi")))
                .andExpect(content().string(not(containsString("class=\"doc-hero\""))));

        // 7. Create Chapter -> Page -> Object and test HTMX partial search
        MvcResult createCh = mockMvc.perform(post("/ui/books/" + bk1Id + "/chapters")
                        .cookie(sessionCookie)
                        .param("title", "Bab UI Pertama"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long chapterId = extractTrailingId(createCh.getResponse().getRedirectedUrl());

        mockMvc.perform(get("/ui/chapters/" + chapterId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bab UI Pertama")))
                .andExpect(content().string(not(containsString("class=\"doc-hero\""))));

        MvcResult createPg = mockMvc.perform(post("/ui/chapters/" + chapterId + "/pages")
                        .cookie(sessionCookie)
                        .param("title", "Halaman UI Satu"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long pageId = extractTrailingId(createPg.getResponse().getRedirectedUrl());

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects")
                        .cookie(sessionCookie)
                        .param("contentMd", "# Panduan WebUI Nodus"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId));

        mockMvc.perform(get("/ui/pages/" + pageId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("# Panduan WebUI Nodus")))
                .andExpect(content().string(containsString("data-inline-edit=\"single\"")))
                .andExpect(content().string(containsString("data-inline-edit=\"multiline\"")))
                .andExpect(content().string(not(containsString("Blok ke-"))))
                .andExpect(content().string(not(containsString("Blok Konten #"))))
                .andExpect(content().string(not(containsString("MARKDOWN | BLOK"))))
                .andExpect(content().string(not(containsString(">Hapus Page<"))))
                .andExpect(content().string(not(containsString(">MARKDOWN<"))))
                .andExpect(content().string(not(containsString(">Salin<"))))
                .andExpect(content().string(containsString("data-sortable-list=\"true\"")))
                .andExpect(content().string(containsString("data-sortable-item=\"true\"")))
                .andExpect(content().string(containsString("data-sidebar-book-id=\"" + bk1Id + "\"")));

        mockMvc.perform(get("/ui/books/" + bk1Id).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bab UI Pertama")))
                .andExpect(content().string(containsString("Halaman UI Satu")))
                .andExpect(content().string(containsString("# Panduan WebUI Nodus")))
                .andExpect(content().string(containsString("href=\"/ui/books/" + bk1Id + "\"")))
                .andExpect(content().string(containsString("id=\"right-outline\"")))
                .andExpect(content().string(containsString("data-tree-toggle=\"outline-chapter-" + chapterId + "\"")))
                .andExpect(content().string(containsString("href=\"#chapter-" + chapterId + "\"")))
                .andExpect(content().string(containsString("href=\"#page-" + pageId + "\"")))
                .andExpect(content().string(containsString("data-inline-edit=\"single\"")))
                .andExpect(content().string(containsString("data-inline-edit=\"multiline\"")))
                .andExpect(content().string(not(containsString("class=\"doc-hero\""))))
                .andExpect(content().string(not(containsString("Urutan #"))))
                .andExpect(content().string(containsString("data-sortable-list=\"true\"")))
                .andExpect(content().string(containsString("data-sidebar-book-id=\"" + bk1Id + "\"")));

        mockMvc.perform(get("/ui/chapters/" + chapterId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Halaman UI Satu")))
                .andExpect(content().string(containsString("# Panduan WebUI Nodus")))
                .andExpect(content().string(containsString("data-inline-edit=\"single\"")))
                .andExpect(content().string(containsString("data-inline-edit=\"multiline\"")))
                .andExpect(content().string(not(containsString("class=\"doc-hero\""))))
                .andExpect(content().string(not(containsString("Posisi #"))))
                .andExpect(content().string(not(containsString("Urutan #"))))
                .andExpect(content().string(containsString("data-sortable-list=\"true\"")))
                .andExpect(content().string(containsString("data-sidebar-book-id=\"" + bk1Id + "\"")));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Bab UI Pertama Dari Book")
                        .param("redirectTo", "book"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bk1Id));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Bab UI Pertama Revisi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId));

        mockMvc.perform(post("/ui/pages/" + pageId + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Halaman UI Satu Dari Chapter")
                        .param("redirectTo", "chapter"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId));

        mockMvc.perform(post("/ui/pages/" + pageId + "/update")
                        .cookie(sessionCookie)
                        .param("title", "Halaman UI Satu Revisi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId));

        Long objId = jdbcTemplate.queryForObject(
                "SELECT id FROM objects WHERE page_id = ? AND deleted_at IS NULL ORDER BY position ASC LIMIT 1",
                Long.class,
                pageId
        );
        assertThat(objId).isNotNull();

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects/" + objId + "/update")
                        .cookie(sessionCookie)
                        .param("contentMd", "# Panduan WebUI Nodus Revisi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId));

        mockMvc.perform(get("/ui/pages/" + pageId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("# Panduan WebUI Nodus Revisi")));

        // Full search view & HTMX partial search fragment
        mockMvc.perform(get("/ui/search").cookie(sessionCookie).param("q", "x"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("minimal 2 karakter")));

        mockMvc.perform(get("/ui/search")
                        .cookie(sessionCookie)
                        .header("HX-Request", "true")
                        .param("q", "WebUI")
                        .param("bookId", String.valueOf(bk1Id)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Halaman UI Satu Revisi")))
                .andExpect(content().string(not(containsString("<!DOCTYPE html>"))));

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects/" + objId + "/delete").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId));

        mockMvc.perform(post("/ui/pages/" + pageId + "/delete").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/delete").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bk1Id));

        mockMvc.perform(post("/ui/books/" + bk2Id + "/delete").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"));

        // 9. Logout clears cookie and redirects to /login
        mockMvc.perform(post("/ui/logout").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"))
                .andExpect(cookie().maxAge(WebUiController.TOKEN_COOKIE_NAME, 0));
    }

    @Test
    void userCanViewOtherUsersBookInReadOnlyModeAndCannotModifyIt() throws Exception {
        // Arman creates a Book -> Chapter -> Page -> Object
        MvcResult armanLogin = mockMvc.perform(post("/login")
                        .param("email", "arman@nodus.local")
                        .param("password", "kmzwa8awa"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Cookie armanCookie = armanLogin.getResponse().getCookie(WebUiController.TOKEN_COOKIE_NAME);
        assertThat(armanCookie).isNotNull();

        MvcResult createBook = mockMvc.perform(post("/ui/books")
                        .cookie(armanCookie)
                        .param("title", "Book WebUi Arman")
                        .param("slug", "book-webui-arman")
                        .param("description", "Catatan arsitektur"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long bookId = extractTrailingId(createBook.getResponse().getRedirectedUrl());
        createdBookIds.add(bookId);

        MvcResult createChapter = mockMvc.perform(post("/ui/books/" + bookId + "/chapters")
                        .cookie(armanCookie)
                        .param("title", "Bab WebUi Arman"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long chapterId = extractTrailingId(createChapter.getResponse().getRedirectedUrl());

        MvcResult createPage = mockMvc.perform(post("/ui/chapters/" + chapterId + "/pages")
                        .cookie(armanCookie)
                        .param("title", "Halaman WebUi Arman"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long pageId = extractTrailingId(createPage.getResponse().getRedirectedUrl());

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects")
                        .cookie(armanCookie)
                        .param("contentMd", "# Blok ReadOnly WebUi"))
                .andExpect(status().is3xxRedirection());

        // Login as second user (Rina Kusuma)
        MvcResult rinaLogin = mockMvc.perform(post("/login")
                        .param("email", "rina@nodus.local")
                        .param("password", "kmzwa8awa"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Cookie rinaCookie = rinaLogin.getResponse().getCookie(WebUiController.TOKEN_COOKIE_NAME);
        assertThat(rinaCookie).isNotNull();

        // Rina sees Arman's Book in the sidebar "Book" section, while /ui/books omits the read-only other-books list
        mockMvc.perform(get("/ui/books").cookie(rinaCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Book WebUi Arman")))
                .andExpect(content().string(containsString("Arman Daniswara")))
                .andExpect(content().string(containsString("sidebar-section-title\">Buku<")))
                .andExpect(content().string(not(containsString("Book Pengguna Lain"))))
                .andExpect(content().string(not(containsString("Baca Book"))));

        // Read-only detail views hide Mode Baca Saja notices and mutating & drag controls
        mockMvc.perform(get("/ui/books/" + bookId).cookie(rinaCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bab WebUi Arman")))
                .andExpect(content().string(not(containsString("Mode Baca Saja"))))
                .andExpect(content().string(not(containsString("data-sortable-list"))))
                .andExpect(content().string(not(containsString("/update"))))
                .andExpect(content().string(not(containsString("Hapus Book Ini"))));

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters/reorder")
                        .cookie(rinaCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + chapterId + "]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/ui/chapters/" + chapterId).cookie(rinaCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Halaman WebUi Arman")))
                .andExpect(content().string(not(containsString("Mode Baca Saja"))));

        mockMvc.perform(get("/ui/pages/" + pageId).cookie(rinaCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("# Blok ReadOnly WebUi")))
                .andExpect(content().string(not(containsString("Mode Baca Saja"))))
                .andExpect(content().string(not(containsString("Tambah Blok Konten"))));

        // Direct POST write attempts by Rina are rejected with Forbidden errorMessage
        String forbiddenMsg = "Anda hanya dapat mengubah Buku milik Anda sendiri";

        mockMvc.perform(post("/ui/books/" + bookId + "/update")
                        .cookie(rinaCookie)
                        .param("title", "Diubah Paksa"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bookId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/books/" + bookId + "/delete").cookie(rinaCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/books/" + bookId + "/move").cookie(rinaCookie).param("direction", "up"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters")
                        .cookie(rinaCookie)
                        .param("title", "Bab Paksa"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bookId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/update")
                        .cookie(rinaCookie)
                        .param("title", "Bab Ubah"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects")
                        .cookie(rinaCookie)
                        .param("contentMd", "Blok Ilegal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        Long armanObjectId = jdbcTemplate.queryForObject(
                "SELECT id FROM objects WHERE page_id = ? AND deleted_at IS NULL LIMIT 1",
                Long.class,
                pageId
        );
        assertThat(armanObjectId).isNotNull();

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters/" + chapterId + "/move")
                        .cookie(rinaCookie)
                        .param("direction", "up"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books/" + bookId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/delete").cookie(rinaCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/pages")
                        .cookie(rinaCookie)
                        .param("title", "Halaman Ilegal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/chapters/" + chapterId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/update")
                        .cookie(rinaCookie)
                        .param("title", "Page Dibajak"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/delete").cookie(rinaCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects/" + armanObjectId + "/update")
                        .cookie(rinaCookie)
                        .param("contentMd", "Blok Dibajak"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects/" + armanObjectId + "/delete").cookie(rinaCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects/" + armanObjectId + "/move")
                        .cookie(rinaCookie)
                        .param("direction", "down"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/pages/" + pageId))
                .andExpect(flash().attribute("errorMessage", containsString(forbiddenMsg)));

        // Verify Arman's Book is still untouched
        mockMvc.perform(get("/ui/books/" + bookId).cookie(armanCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Book WebUi Arman")));
    }

    private Long extractTrailingId(String url) {
        assertThat(url).isNotBlank();
        return Long.parseLong(url.substring(url.lastIndexOf('/') + 1));
    }
}
