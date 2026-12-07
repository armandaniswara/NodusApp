package com.example.nodus;

import com.jayway.jsonpath.JsonPath;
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
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class RestApiIntegrationTest {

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
    void openApiExposesExactly28EndpointsAndBearerAuth() throws Exception {
        MvcResult docsResult = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andReturn();

        String body = docsResult.getResponse().getContentAsString();
        Map<String, Map<String, Object>> paths = JsonPath.read(body, "$.paths");

        assertThat(paths).containsKey("/search");
        assertThat(paths).containsKey("/books");
        assertThat(paths).containsKey("/books/{book_id}/chapters");
        assertThat(paths).containsKey("/chapters/{chapter_id}/pages");

        int operationCount = paths.values().stream()
                .mapToInt(methods -> methods.size())
                .sum();
        assertThat(operationCount).isEqualTo(28);

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    void fullAuthCrudAndReorderLifecycle() throws Exception {
        // 1. Unauthenticated requests return 401
        mockMvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));

        mockMvc.perform(get("/books"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));

        // 2a. Non-email username is rejected with 400 validation_failed
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"Arman Daniswara","password":"kmzwa8awa"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"));

        // 2b. Wrong credentials return 401
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"arman@nodus.local","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));

        // 3. Valid dummy user login via email
        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"arman@nodus.local","password":"kmzwa8awa"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.name").value("Arman Daniswara"))
                .andReturn();

        String token = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.token");
        Long armanUserId = ((Number) JsonPath.read(loginResult.getResponse().getContentAsString(), "$.user.id")).longValue();
        String authHeader = "Bearer " + token;

        // 4. GET /me returns logged-in profile
        mockMvc.perform(get("/me").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Arman Daniswara"));

        // 5. Create two Books and test 409 slug conflict & 400 validation
        mockMvc.perform(post("/books")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"));

        MvcResult bk1Res = mockMvc.perform(post("/books")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Book Uji Satu","slug":"book-uji-satu","description":"Deskripsi 1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();
        Long book1Id = ((Number) JsonPath.read(bk1Res.getResponse().getContentAsString(), "$.id")).longValue();
        createdBookIds.add(book1Id);

        mockMvc.perform(post("/books")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Duplikat","slug":"book-uji-satu"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("slug_conflict"));

        MvcResult bk2Res = mockMvc.perform(post("/books")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Book Uji Dua","slug":"book-uji-dua"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long book2Id = ((Number) JsonPath.read(bk2Res.getResponse().getContentAsString(), "$.id")).longValue();
        createdBookIds.add(book2Id);

        // PATCH & GET book
        mockMvc.perform(patch("/books/" + book1Id)
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Book Uji Satu Revisi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Book Uji Satu Revisi"))
                .andExpect(jsonPath("$.slug").value("book-uji-satu"));

        mockMvc.perform(get("/books/" + book1Id).header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Book Uji Satu Revisi"));

        // Reorder Books (preserve any pre-existing books by Arman first, then swap book2 before book1)
        String existingBooksBody = mockMvc.perform(get("/books?size=100").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        List<Number> allArmanBookIds = JsonPath.read(
                existingBooksBody,
                "$.items[?(@.createdBy == " + armanUserId + ")].id"
        );
        List<Long> otherArmanIds = allArmanBookIds.stream()
                .map(Number::longValue)
                .filter(id -> !id.equals(book1Id) && !id.equals(book2Id))
                .toList();
        List<Long> reorderBookIds = new ArrayList<>(otherArmanIds);
        reorderBookIds.add(book2Id);
        reorderBookIds.add(book1Id);
        String reorderPayload = "{\"ids\":[" + reorderBookIds.stream()
                .map(String::valueOf)
                .reduce((a, b) -> a + "," + b)
                .orElse("") + "]}";

        mockMvc.perform(put("/books/reorder")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reorderPayload))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/books?size=100").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[" + otherArmanIds.size() + "].id").value(book2Id));

        // 6. Chapter -> Page -> Object CRUD & Reorder
        MvcResult ch1Res = mockMvc.perform(post("/books/" + book1Id + "/chapters")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab 1"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long chapterId = ((Number) JsonPath.read(ch1Res.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult ch2Res = mockMvc.perform(post("/books/" + book1Id + "/chapters")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab 2"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long chapter2Id = ((Number) JsonPath.read(ch2Res.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(patch("/chapters/" + chapterId)
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab 1 Revisi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bab 1 Revisi"));

        mockMvc.perform(get("/chapters/" + chapterId).header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bab 1 Revisi"));

        mockMvc.perform(put("/books/" + book1Id + "/chapters/reorder")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + chapter2Id + "," + chapterId + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/books/" + book1Id + "/chapters").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(chapter2Id));

        MvcResult page1Res = mockMvc.perform(post("/chapters/" + chapterId + "/pages")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman A"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long page1Id = ((Number) JsonPath.read(page1Res.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult page2Res = mockMvc.perform(post("/chapters/" + chapterId + "/pages")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman B"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long page2Id = ((Number) JsonPath.read(page2Res.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(patch("/pages/" + page1Id)
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman A Revisi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Halaman A Revisi"));

        // Invalid page reorder returns 400 invalid_reorder
        mockMvc.perform(put("/chapters/" + chapterId + "/pages/reorder")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + page1Id + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("invalid_reorder"));

        // Valid page reorder
        mockMvc.perform(put("/chapters/" + chapterId + "/pages/reorder")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + page2Id + "," + page1Id + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/chapters/" + chapterId + "/pages").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(page2Id));

        // Object CRUD, Reorder + ?include=objects
        MvcResult obj1Res = mockMvc.perform(post("/pages/" + page1Id + "/objects")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"# Halo Nodus"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long objId = ((Number) JsonPath.read(obj1Res.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult obj2Res = mockMvc.perform(post("/pages/" + page1Id + "/objects")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"Paragraf kedua"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long obj2Id = ((Number) JsonPath.read(obj2Res.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(patch("/objects/" + objId)
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"# Halo Nodus v2"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentMd").value("# Halo Nodus v2"));

        mockMvc.perform(get("/objects/" + objId).header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentMd").value("# Halo Nodus v2"));

        mockMvc.perform(put("/pages/" + page1Id + "/objects/reorder")
                        .header("Authorization", authHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + obj2Id + "," + objId + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/pages/" + page1Id + "/objects").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(obj2Id));

        mockMvc.perform(get("/pages/" + page1Id + "?include=objects").header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objects[0].id").value(obj2Id))
                .andExpect(jsonPath("$.objects[1].contentMd").value("# Halo Nodus v2"));

        // Search finds Markdown object and rejects too short query
        mockMvc.perform(get("/search?q=x").header("Authorization", authHeader))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("validation_failed"));

        mockMvc.perform(get("/search?q=Nodus&bookId=" + book1Id).header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].type").value("object"))
                .andExpect(jsonPath("$.items[0].id").value(objId))
                .andExpect(jsonPath("$.items[0].path.bookId").value(book1Id));

        mockMvc.perform(delete("/objects/" + obj2Id).header("Authorization", authHeader))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/pages/" + page2Id).header("Authorization", authHeader))
                .andExpect(status().isNoContent());

        // Soft delete chapter cascades to page & object
        mockMvc.perform(delete("/chapters/" + chapterId).header("Authorization", authHeader))
                .andExpect(status().isNoContent());

        // Soft-deleted objects no longer appear in search
        mockMvc.perform(get("/search?q=Nodus&bookId=" + book1Id).header("Authorization", authHeader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(get("/pages/" + page1Id).header("Authorization", authHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));

        mockMvc.perform(get("/objects/" + objId).header("Authorization", authHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));

        // Soft delete Book
        mockMvc.perform(delete("/books/" + book1Id).header("Authorization", authHeader))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/books/" + book1Id).header("Authorization", authHeader))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));

        // 7. Logout revokes token
        mockMvc.perform(post("/auth/logout").header("Authorization", authHeader))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/me").header("Authorization", authHeader))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"));
    }

    @Test
    void userCanViewOtherUsersBooksButCannotModifyThem() throws Exception {
        // Login User 1 (Arman Daniswara)
        String tokenArman = loginAs("arman@nodus.local", "kmzwa8awa");
        String authArman = "Bearer " + tokenArman;

        MvcResult bkRes = mockMvc.perform(post("/books")
                        .header("Authorization", authArman)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Book Publik Arman","slug":"book-publik-arman","description":"Dokumentasi bersama"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long bookId = ((Number) JsonPath.read(bkRes.getResponse().getContentAsString(), "$.id")).longValue();
        createdBookIds.add(bookId);

        MvcResult chRes = mockMvc.perform(post("/books/" + bookId + "/chapters")
                        .header("Authorization", authArman)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab Publik Arman"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long chapterId = ((Number) JsonPath.read(chRes.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult pgRes = mockMvc.perform(post("/chapters/" + chapterId + "/pages")
                        .header("Authorization", authArman)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman Publik Arman"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long pgId = ((Number) JsonPath.read(pgRes.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult objRes = mockMvc.perform(post("/pages/" + pgId + "/objects")
                        .header("Authorization", authArman)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"# Konten Bersama Arman"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long objId = ((Number) JsonPath.read(objRes.getResponse().getContentAsString(), "$.id")).longValue();

        // Login User 2 (Rina Kusuma)
        String tokenRina = loginAs("rina@nodus.local", "kmzwa8awa");
        String authRina = "Bearer " + tokenRina;

        // Rina CAN read and search Arman's Book, Chapter, Page, and Object
        mockMvc.perform(get("/books").header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + bookId + ")].title").value("Book Publik Arman"))
                .andExpect(jsonPath("$.items[?(@.id == " + bookId + ")].createdByName").value("Arman Daniswara"));

        mockMvc.perform(get("/books/" + bookId).header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdByName").value("Arman Daniswara"));

        mockMvc.perform(get("/books/" + bookId + "/chapters").header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(chapterId));

        mockMvc.perform(get("/chapters/" + chapterId).header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bab Publik Arman"));

        mockMvc.perform(get("/pages/" + pgId + "?include=objects").header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objects[0].contentMd").value("# Konten Bersama Arman"));

        mockMvc.perform(get("/objects/" + objId).header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentMd").value("# Konten Bersama Arman"));

        mockMvc.perform(get("/search?q=Bersama&bookId=" + bookId).header("Authorization", authRina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(objId));

        // Rina CANNOT edit/create/delete/reorder anything inside Arman's Book -> 403 Forbidden
        mockMvc.perform(patch("/books/" + bookId)
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Dibajak Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(delete("/books/" + bookId).header("Authorization", authRina))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(post("/books/" + bookId + "/chapters")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab Sisipan Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(patch("/chapters/" + chapterId)
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Bab Diubah Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(delete("/chapters/" + chapterId).header("Authorization", authRina))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(put("/books/" + bookId + "/chapters/reorder")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + chapterId + "]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(post("/chapters/" + chapterId + "/pages")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(patch("/pages/" + pgId)
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Halaman Diubah Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(delete("/pages/" + pgId).header("Authorization", authRina))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(put("/chapters/" + chapterId + "/pages/reorder")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + pgId + "]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(post("/pages/" + pgId + "/objects")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"Sisipan Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(patch("/objects/" + objId)
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"contentMd":"Diubah Rina"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(delete("/objects/" + objId).header("Authorization", authRina))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        mockMvc.perform(put("/pages/" + pgId + "/objects/reorder")
                        .header("Authorization", authRina)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + objId + "]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("forbidden"));

        // Verify Arman's data remained untouched
        mockMvc.perform(get("/objects/" + objId).header("Authorization", authArman))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentMd").value("# Konten Bersama Arman"));
    }

    private String loginAs(String email, String password) throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(loginResult.getResponse().getContentAsString(), "$.token");
    }
}
