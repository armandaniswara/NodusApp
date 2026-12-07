package com.example.nodus;

import com.example.nodus.service.AuthService;
import com.example.nodus.service.MarkdownService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@DisplayName("Nodus Full-Project Smoke Tests")
class SmokeTest {

    private static final Pattern TRAILING_ID = Pattern.compile("/(\\d+)(?:#.*)?$");
    private static final Pattern TOKEN_FIELD = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ID_FIELD = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MarkdownService markdownService;

    @Autowired
    private AuthService authService;

    @Autowired
    private StringRedisTemplate redisTemplate;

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
    @DisplayName("01. Root URL / redirects to /login")
    void rootRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("02. Login page renders brand Nodus, LPS logo, and login form")
    void loginPageRendersBrandAndLogo() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"login-brand-title\">Login</div>")))
                .andExpect(content().string(containsString("/img/lps-logo.png")))
                .andExpect(content().string(containsString("Nodus")));
    }

    @Test
    @DisplayName("03. Stylesheet /css/nodus.css loads with core layout and component classes")
    void stylesheetNodusCssLoadsWithCoreTokens() throws Exception {
        mockMvc.perform(get("/css/nodus.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".site-header")))
                .andExpect(content().string(containsString(".book-pager")))
                .andExpect(content().string(containsString(".md-code-card")));
    }

    @Test
    @DisplayName("04. Script /js/nodus.js loads with profile menu, syntax highlight, and multiline reader")
    void javascriptNodusJsLoadsWithCoreHandlers() throws Exception {
        mockMvc.perform(get("/js/nodus.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("initProfileMenu")))
                .andExpect(content().string(containsString("highlightCode")))
                .andExpect(content().string(containsString("readMultilineRaw")));
    }

    @Test
    @DisplayName("05. Static LPS logos and favicons return 200 OK")
    void lpsLogosAndFaviconsLoadCleanly() throws Exception {
        mockMvc.perform(get("/img/lps-logo.png")).andExpect(status().isOk());
        mockMvc.perform(get("/img/lps-logo-white.png")).andExpect(status().isOk());
        mockMvc.perform(get("/img/lps-favicon.png")).andExpect(status().isOk());
        mockMvc.perform(get("/favicon.ico")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("06. OpenAPI /v3/api-docs exposes REST endpoints and hides Web UI routes")
    void openApiDocsExposeRestAndHideWebUi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"openapi\"")))
                .andExpect(content().string(containsString("\"/books\"")))
                .andExpect(content().string(not(containsString("\"/ui/books\""))));
    }

    @Test
    @DisplayName("07. Swagger UI endpoint /swagger-ui.html is reachable")
    void swaggerUiEndpointRedirectsCleanly() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("08. Flyway migrations V1 through V5 completed successfully in PostgreSQL")
    void flywayMigrationsV1ToV5Succeeded() {
        Integer flywaySuccessCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true",
                Integer.class
        );
        assertThat(flywaySuccessCount).isNotNull().isGreaterThanOrEqualTo(5);

        Boolean hasV5 = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '5' AND success = true)",
                Boolean.class
        );
        assertThat(hasV5).isTrue();
    }

    @Test
    @DisplayName("09. Seeded demo users Arman Daniswara and Rina Kusuma exist and are active")
    void seededDemoUsersAreActiveInDatabase() {
        Integer activeDemoUsers = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM users WHERE deleted_at IS NULL AND email IN ('arman@nodus.local', 'rina@nodus.local')",
                Integer.class
        );
        assertThat(activeDemoUsers).isEqualTo(2);
    }

    @Test
    @DisplayName("10. Unauthenticated GET /ui/books redirects to /login")
    void unauthenticatedWebUiBooksRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/ui/books"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("11. Unauthenticated GET /ui/search redirects to /login")
    void unauthenticatedWebUiSearchRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/ui/search"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("12. Unauthenticated REST endpoints /me, /books, and /search return 401")
    void unauthenticatedRestEndpointsReturn401() throws Exception {
        mockMvc.perform(get("/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/books")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/search").param("q", "nodus")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("13. Invalid or non-email credentials on POST /auth/login are rejected")
    void invalidRestLoginReturns401() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Arman Daniswara\",\"password\":\"kmzwa8awa\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"arman@nodus.local\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("14. Web UI login sets NODUS_TOKEN cookie and redirects to /ui/books")
    void webUiLoginSetsHttpOnlySessionCookie() throws Exception {
        Cookie sessionCookie = loginWebUi();
        assertThat(sessionCookie.getName()).isEqualTo("NODUS_TOKEN");
        assertThat(sessionCookie.isHttpOnly()).isTrue();
    }

    @Test
    @DisplayName("15. Authenticated /ui/books renders shell, sidebar, drawer toggle, and profile menu")
    void webUiBooksListRendersShellAndMobileDrawer() throws Exception {
        Cookie sessionCookie = loginWebUi();

        mockMvc.perform(get("/ui/books").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kelola Buku")))
                .andExpect(content().string(containsString("Tambah Buku")))
                .andExpect(content().string(containsString("Koleksi Aktif")))
                .andExpect(content().string(containsString("id=\"drawer-toggle\"")))
                .andExpect(content().string(containsString("id=\"sidebar-nav\"")))
                .andExpect(content().string(containsString("id=\"profile-dropdown\"")))
                .andExpect(content().string(containsString("class=\"header-search\"")))
                .andExpect(content().string(not(containsString("id=\"right-outline\""))));
    }

    @Test
    @DisplayName("16. Web UI full-text search /ui/search returns matching documentation")
    void webUiFullTextSearchReturnsMatchingResults() throws Exception {
        Cookie sessionCookie = loginWebUi();

        mockMvc.perform(get("/ui/search").param("q", "PostgreSQL").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("PostgreSQL")));
    }

    @Test
    @DisplayName("17. Web UI creating a Book renders 3-column layout, right outline, and book pager")
    void webUiCreateAndViewBookWith3ColumnLayoutAndPager() throws Exception {
        Cookie sessionCookie = loginWebUi();
        long ts = System.currentTimeMillis();
        String slug = "smoke-book-" + ts;
        Long bookId = createBookViaWebUi(sessionCookie, "Buku Smoke Layout", slug);
        createBookViaWebUi(sessionCookie, "Buku Smoke Pager Next", "smoke-book-next-" + ts);

        mockMvc.perform(get("/ui/books/" + bookId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("has-right-sidebar")))
                .andExpect(content().string(containsString("id=\"right-outline\"")))
                .andExpect(content().string(containsString("class=\"book-pager\"")))
                .andExpect(content().string(containsString("Buku Smoke Layout")))
                .andExpect(content().string(containsString("/" + slug)));
    }

    @Test
    @DisplayName("18. Web UI creating chapters with descriptions and reordering them persists cleanly")
    void webUiCreateUpdateAndReorderChaptersWithDescription() throws Exception {
        Cookie sessionCookie = loginWebUi();
        Long bookId = createBookViaWebUi(sessionCookie, "Buku Smoke Chapters", "smoke-ch-" + System.currentTimeMillis());

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters")
                        .cookie(sessionCookie)
                        .param("title", "Chapter Satu")
                        .param("description", "Deskripsi Chapter Satu")
                        .param("redirectTo", "book"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters")
                        .cookie(sessionCookie)
                        .param("title", "Chapter Dua")
                        .param("description", "Deskripsi Chapter Dua")
                        .param("redirectTo", "book"))
                .andExpect(status().is3xxRedirection());

        List<Long> chapterIds = jdbcTemplate.queryForList(
                "SELECT id FROM chapters WHERE book_id = ? AND deleted_at IS NULL ORDER BY position ASC, id ASC",
                Long.class,
                bookId
        );
        assertThat(chapterIds).hasSize(2);

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters/reorder")
                        .cookie(sessionCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + chapterIds.get(1) + "," + chapterIds.get(0) + "]}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/ui/books/" + bookId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Deskripsi Chapter Satu")))
                .andExpect(content().string(containsString("Deskripsi Chapter Dua")));
    }

    @Test
    @DisplayName("19. Web UI creating Page with description and Markdown block renders across book, chapter, and page views")
    void webUiCreatePageWithDescriptionAndMarkdownBlock() throws Exception {
        Cookie sessionCookie = loginWebUi();
        Long bookId = createBookViaWebUi(sessionCookie, "Buku Smoke Page", "smoke-pg-" + System.currentTimeMillis());

        mockMvc.perform(post("/ui/books/" + bookId + "/chapters")
                        .cookie(sessionCookie)
                        .param("title", "Chapter Halaman")
                        .param("redirectTo", "book"))
                .andExpect(status().is3xxRedirection());
        Long chapterId = jdbcTemplate.queryForObject(
                "SELECT id FROM chapters WHERE book_id = ? AND deleted_at IS NULL ORDER BY id DESC LIMIT 1",
                Long.class,
                bookId
        );

        mockMvc.perform(post("/ui/chapters/" + chapterId + "/pages")
                        .cookie(sessionCookie)
                        .param("title", "Halaman Smoke")
                        .param("description", "Deskripsi Halaman Smoke")
                        .param("redirectTo", "book")
                        .param("bookId", String.valueOf(bookId)))
                .andExpect(status().is3xxRedirection());
        Long pageId = jdbcTemplate.queryForObject(
                "SELECT id FROM pages WHERE chapter_id = ? AND deleted_at IS NULL ORDER BY id DESC LIMIT 1",
                Long.class,
                chapterId
        );

        mockMvc.perform(post("/ui/pages/" + pageId + "/objects")
                        .cookie(sessionCookie)
                        .param("contentMd", "### Blok Smoke\n\nIsi konten verifikasi.")
                        .param("redirectTo", "book")
                        .param("bookId", String.valueOf(bookId)))
                .andExpect(status().is3xxRedirection());
        Long blockId = jdbcTemplate.queryForObject(
                "SELECT id FROM objects WHERE page_id = ? AND deleted_at IS NULL ORDER BY id DESC LIMIT 1",
                Long.class,
                pageId
        );

        mockMvc.perform(get("/ui/books/" + bookId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Deskripsi Halaman Smoke")))
                .andExpect(content().string(containsString("id=\"block-" + blockId + "\"")))
                .andExpect(content().string(containsString("href=\"#block-" + blockId + "\"")));

        mockMvc.perform(get("/ui/chapters/" + chapterId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Halaman Smoke")));

        mockMvc.perform(get("/ui/pages/" + pageId).cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Blok Smoke")));
    }

    @Test
    @DisplayName("20. Web UI POST /ui/logout clears NODUS_TOKEN cookie and redirects to /login")
    void webUiLogoutRevokesSessionAndClearsCookie() throws Exception {
        Cookie sessionCookie = loginWebUi();

        mockMvc.perform(post("/ui/logout").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"))
                .andExpect(cookie().maxAge("NODUS_TOKEN", 0));
    }

    @Test
    @DisplayName("21. REST API login, GET /me, and logout lifecycle work cleanly")
    void restApiAuthLoginMeAndLogoutWork() throws Exception {
        String token = loginRestApi("arman@nodus.local", "kmzwa8awa");

        mockMvc.perform(get("/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Arman Daniswara"));

        mockMvc.perform(post("/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("22. REST API Book -> Chapter(+desc) -> Page(+desc) -> Object CRUD works end-to-end")
    void restApiBookChapterPageObjectCrudWithDescriptions() throws Exception {
        String token = loginRestApi("arman@nodus.local", "kmzwa8awa");
        Long bookId = createBookViaRestApi(token, "RestSmokeBook" + System.currentTimeMillis());

        MvcResult chRes = mockMvc.perform(post("/books/" + bookId + "/chapters")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"API Chapter\",\"description\":\"Deskripsi API Chapter\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Deskripsi API Chapter"))
                .andReturn();
        Long chapterId = extractJsonId(chRes.getResponse().getContentAsString());

        MvcResult pgRes = mockMvc.perform(post("/chapters/" + chapterId + "/pages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"API Page\",\"description\":\"Deskripsi API Page\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Deskripsi API Page"))
                .andReturn();
        Long pageId = extractJsonId(pgRes.getResponse().getContentAsString());

        mockMvc.perform(post("/pages/" + pageId + "/objects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentMd\":\"### API Block\\n\\nKonten REST\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/pages/" + pageId)
                        .param("include", "objects")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objects.length()").value(1));
    }

    @Test
    @DisplayName("23. REST API GET /search finds newly created Book content via Full-Text Search")
    void restApiFullTextSearchFindsCreatedContent() throws Exception {
        String token = loginRestApi("arman@nodus.local", "kmzwa8awa");
        String keyword = "FtsSmokeToken" + System.currentTimeMillis();
        createBookViaRestApi(token, keyword);

        mockMvc.perform(get("/search")
                        .param("q", keyword)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty());
    }

    @Test
    @DisplayName("24. REST API ownership guard returns 403 Forbidden for cross-user edits")
    void restApiCrossUserEditReturns403Forbidden() throws Exception {
        String armanToken = loginRestApi("arman@nodus.local", "kmzwa8awa");
        String rinaToken = loginRestApi("rina@nodus.local", "kmzwa8awa");
        Long bookId = createBookViaRestApi(armanToken, "ArmanOwned" + System.currentTimeMillis());

        mockMvc.perform(patch("/books/" + bookId)
                        .header("Authorization", "Bearer " + rinaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Unauthorized Edit\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));
    }

    @Test
    @DisplayName("25. REST API DELETE /books/{id} soft deletes book and subsequent GET returns 404")
    void restApiSoftDeleteHidesBookWith404() throws Exception {
        String token = loginRestApi("arman@nodus.local", "kmzwa8awa");
        Long bookId = createBookViaRestApi(token, "SoftDeleteSmoke" + System.currentTimeMillis());

        mockMvc.perform(delete("/books/" + bookId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/books/" + bookId).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("26. MarkdownService renders safe HTML and neutralizes script/javascript XSS payloads")
    void markdownServiceRendersSafeHtmlAndNeutralizesXss() {
        String rendered = markdownService.renderSafeHtml(
                "# Judul Aman\n\nTeks **tebal** dengan <script>alert('xss')</script> dan [link](javascript:alert(1))."
        );
        assertThat(rendered).contains("<h1>Judul Aman</h1>");
        assertThat(rendered).contains("<strong>tebal</strong>");
        assertThat(rendered).doesNotContain("<script>");
        assertThat(rendered).doesNotContain("javascript:");
    }

    @Test
    @DisplayName("27. MarkdownService sanitizeHtml strips iframe, img onerror, and inline event handlers")
    void markdownServiceSanitizeHtmlStripsDangerousTagsAndHandlers() {
        String sanitized = markdownService.sanitizeHtml(
                "<p onclick=\"alert(1)\">Halo</p><iframe src=\"https://evil.test\"></iframe><img src=x onerror=alert(2)>"
        );
        assertThat(sanitized).isEqualTo("<p>Halo</p>");
    }

    @Test
    @DisplayName("28. Signed JWT Web UI session is stored in Redis and removed on logout")
    void redisStoresAndRemovesWebUiSessionToken() throws Exception {
        Cookie sessionCookie = loginWebUi();
        String jwt = sessionCookie.getValue();
        assertThat(jwt.split("\\.")).hasSize(3);

        String redisKey = authService.extractSessionKey(jwt);
        String storedUserId = redisTemplate.opsForValue().get(redisKey);
        assertThat(storedUserId).isNotBlank();

        mockMvc.perform(post("/ui/logout").cookie(sessionCookie))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        assertThat(redisTemplate.opsForValue().get(redisKey)).isNull();
    }

    private Cookie loginWebUi() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .param("email", "arman@nodus.local")
                        .param("password", "kmzwa8awa"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ui/books"))
                .andReturn();

        Cookie cookie = loginResult.getResponse().getCookie("NODUS_TOKEN");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        return cookie;
    }

    private String loginRestApi(String email, String password) throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        Matcher matcher = TOKEN_FIELD.matcher(loginRes.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private Long createBookViaWebUi(Cookie sessionCookie, String title, String slug) throws Exception {
        MvcResult res = mockMvc.perform(post("/ui/books")
                        .cookie(sessionCookie)
                        .param("title", title)
                        .param("slug", slug)
                        .param("description", "Deskripsi smoke test otomatis."))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        Long bookId = extractId(res.getResponse().getRedirectedUrl());
        assertThat(bookId).isNotNull();
        createdBookIds.add(bookId);
        return bookId;
    }

    private Long createBookViaRestApi(String token, String title) throws Exception {
        MvcResult bookRes = mockMvc.perform(post("/books")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"description\":\"REST API smoke book\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Long bookId = extractJsonId(bookRes.getResponse().getContentAsString());
        assertThat(bookId).isNotNull();
        createdBookIds.add(bookId);
        return bookId;
    }

    private Long extractId(String url) {
        if (url == null) {
            return null;
        }
        Matcher m = TRAILING_ID.matcher(url);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }

    private Long extractJsonId(String json) {
        Matcher m = ID_FIELD.matcher(json);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }
}
