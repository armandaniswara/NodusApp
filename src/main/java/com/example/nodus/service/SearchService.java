package com.example.nodus.service;

import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.SearchPathResponse;
import com.example.nodus.dto.SearchResultResponse;
import com.example.nodus.exception.BadRequestException;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Types;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class SearchService {

    private static final Set<String> ALLOWED_TYPES = Set.of("book", "chapter", "page", "object");

    private static final String BASE_UNION_SQL =
            "SELECT 'book' AS type, b.id AS id, b.title AS title, "
            + "ts_headline('simple', COALESCE(b.title, ''), plainto_tsquery('simple', :q)) AS snippet, "
            + "b.id AS book_id, b.title AS book_title, "
            + "CAST(NULL AS BIGINT) AS chapter_id, CAST(NULL AS VARCHAR) AS chapter_title, "
            + "CAST(NULL AS BIGINT) AS page_id, CAST(NULL AS VARCHAR) AS page_title, "
            + "ts_rank(to_tsvector('simple', b.title), plainto_tsquery('simple', :q)) AS rank "
            + "FROM books b "
            + "WHERE :includeBook = TRUE AND b.deleted_at IS NULL "
            + "AND (:filterByBook = FALSE OR b.id = :bookId) "
            + "AND to_tsvector('simple', b.title) @@ plainto_tsquery('simple', :q) "
            + "UNION ALL "
            + "SELECT 'chapter' AS type, c.id AS id, c.title AS title, "
            + "ts_headline('simple', COALESCE(c.title, ''), plainto_tsquery('simple', :q)) AS snippet, "
            + "b.id AS book_id, b.title AS book_title, "
            + "c.id AS chapter_id, c.title AS chapter_title, "
            + "CAST(NULL AS BIGINT) AS page_id, CAST(NULL AS VARCHAR) AS page_title, "
            + "ts_rank(to_tsvector('simple', c.title), plainto_tsquery('simple', :q)) AS rank "
            + "FROM chapters c JOIN books b ON b.id = c.book_id "
            + "WHERE :includeChapter = TRUE AND c.deleted_at IS NULL AND b.deleted_at IS NULL "
            + "AND (:filterByBook = FALSE OR b.id = :bookId) "
            + "AND to_tsvector('simple', c.title) @@ plainto_tsquery('simple', :q) "
            + "UNION ALL "
            + "SELECT 'page' AS type, p.id AS id, p.title AS title, "
            + "ts_headline('simple', COALESCE(p.title, ''), plainto_tsquery('simple', :q)) AS snippet, "
            + "b.id AS book_id, b.title AS book_title, "
            + "c.id AS chapter_id, c.title AS chapter_title, "
            + "p.id AS page_id, p.title AS page_title, "
            + "ts_rank(to_tsvector('simple', p.title), plainto_tsquery('simple', :q)) AS rank "
            + "FROM pages p JOIN chapters c ON c.id = p.chapter_id JOIN books b ON b.id = c.book_id "
            + "WHERE :includePage = TRUE AND p.deleted_at IS NULL AND c.deleted_at IS NULL AND b.deleted_at IS NULL "
            + "AND (:filterByBook = FALSE OR b.id = :bookId) "
            + "AND to_tsvector('simple', p.title) @@ plainto_tsquery('simple', :q) "
            + "UNION ALL "
            + "SELECT 'object' AS type, o.id AS id, p.title AS title, "
            + "ts_headline('simple', COALESCE(o.content_md, ''), plainto_tsquery('simple', :q)) AS snippet, "
            + "b.id AS book_id, b.title AS book_title, "
            + "c.id AS chapter_id, c.title AS chapter_title, "
            + "p.id AS page_id, p.title AS page_title, "
            + "ts_rank(to_tsvector('simple', o.content_md), plainto_tsquery('simple', :q)) AS rank "
            + "FROM objects o JOIN pages p ON p.id = o.page_id JOIN chapters c ON c.id = p.chapter_id JOIN books b ON b.id = c.book_id "
            + "WHERE :includeObject = TRUE AND o.deleted_at IS NULL AND p.deleted_at IS NULL AND c.deleted_at IS NULL AND b.deleted_at IS NULL "
            + "AND (:filterByBook = FALSE OR b.id = :bookId) "
            + "AND to_tsvector('simple', o.content_md) @@ plainto_tsquery('simple', :q)";

    private static final String COUNT_SQL = "SELECT COUNT(*) FROM (" + BASE_UNION_SQL + ") AS search_count";

    private static final String DATA_SQL =
            "SELECT type, id, title, snippet, book_id, book_title, chapter_id, chapter_title, page_id, page_title "
            + "FROM (" + BASE_UNION_SQL + ") AS search_results "
            + "ORDER BY rank DESC, id ASC "
            + "LIMIT :limit OFFSET :offset";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public SearchService(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PagedResponse<SearchResultResponse> search(String q, String type, Long bookId, int page, int size) {
        String trimmedQuery = q == null ? "" : q.trim();
        if (trimmedQuery.length() < 2) {
            throw new BadRequestException("q", "minimal 2 karakter", "Parameter pencarian tidak valid");
        }

        Pageable pageable = ServiceSupport.toPageable(page, size);
        Set<String> types = parseTypes(type);

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("q", trimmedQuery)
                .addValue("includeBook", types.contains("book"))
                .addValue("includeChapter", types.contains("chapter"))
                .addValue("includePage", types.contains("page"))
                .addValue("includeObject", types.contains("object"))
                .addValue("filterByBook", bookId != null)
                .addValue("bookId", bookId, Types.BIGINT)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        Long totalObj = jdbcTemplate.queryForObject(COUNT_SQL, params, Long.class);
        long totalItems = totalObj != null ? totalObj : 0L;

        List<SearchResultResponse> items = jdbcTemplate.query(DATA_SQL, params, (rs, rowNum) -> new SearchResultResponse(
                rs.getString("type"),
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("snippet"),
                new SearchPathResponse(
                        rs.getObject("book_id", Long.class),
                        rs.getString("book_title"),
                        rs.getObject("chapter_id", Long.class),
                        rs.getString("chapter_title"),
                        rs.getObject("page_id", Long.class),
                        rs.getString("page_title")
                )
        ));

        int totalPages = (int) Math.ceil((double) totalItems / pageable.getPageSize());
        return new PagedResponse<>(items, page, size, totalItems, totalPages);
    }

    private Set<String> parseTypes(String type) {
        if (type == null || type.isBlank()) {
            return ALLOWED_TYPES;
        }
        Set<String> parsed = new LinkedHashSet<>();
        for (String token : type.split(",")) {
            String normalized = token.trim().toLowerCase(Locale.ROOT);
            if (!ALLOWED_TYPES.contains(normalized)) {
                throw new BadRequestException(
                        "type",
                        "nilai '" + token.trim() + "' tidak valid; gunakan book, chapter, page, atau object",
                        "Parameter tipe pencarian tidak valid"
                );
            }
            parsed.add(normalized);
        }
        return parsed;
    }
}
