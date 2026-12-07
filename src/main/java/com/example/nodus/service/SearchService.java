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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class SearchService {

    private static final Set<String> ALLOWED_TYPES = Set.of("book", "chapter", "page", "object");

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

        String unionSql = buildUnionSql(types, bookId != null);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("q", trimmedQuery)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        if (bookId != null) {
            params.addValue("bookId", bookId);
        }

        Long totalObj = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM (" + unionSql + ") AS search_count",
                params,
                Long.class
        );
        long totalItems = totalObj != null ? totalObj : 0L;

        String dataSql = "SELECT type, id, title, snippet, book_id, book_title, chapter_id, chapter_title, page_id, page_title "
                + "FROM (" + unionSql + ") AS search_results "
                + "ORDER BY rank DESC, id ASC "
                + "LIMIT :limit OFFSET :offset";

        List<SearchResultResponse> items = jdbcTemplate.query(dataSql, params, (rs, rowNum) -> new SearchResultResponse(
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

    private String buildUnionSql(Set<String> types, boolean filterByBookId) {
        String bookFilter = filterByBookId ? " AND b.id = :bookId" : "";
        List<String> branches = new ArrayList<>();

        if (types.contains("book")) {
            branches.add(branchSql(
                    "book", "b.id", "b.title", "b.title",
                    "CAST(NULL AS BIGINT)", "CAST(NULL AS VARCHAR)",
                    "CAST(NULL AS BIGINT)", "CAST(NULL AS VARCHAR)",
                    "FROM books b",
                    "WHERE b.deleted_at IS NULL" + bookFilter
            ));
        }
        if (types.contains("chapter")) {
            branches.add(branchSql(
                    "chapter", "c.id", "c.title", "c.title",
                    "c.id", "c.title",
                    "CAST(NULL AS BIGINT)", "CAST(NULL AS VARCHAR)",
                    "FROM chapters c JOIN books b ON b.id = c.book_id",
                    "WHERE c.deleted_at IS NULL AND b.deleted_at IS NULL" + bookFilter
            ));
        }
        if (types.contains("page")) {
            branches.add(branchSql(
                    "page", "p.id", "p.title", "p.title",
                    "c.id", "c.title",
                    "p.id", "p.title",
                    "FROM pages p JOIN chapters c ON c.id = p.chapter_id JOIN books b ON b.id = c.book_id",
                    "WHERE p.deleted_at IS NULL AND c.deleted_at IS NULL AND b.deleted_at IS NULL" + bookFilter
            ));
        }
        if (types.contains("object")) {
            branches.add(branchSql(
                    "object", "o.id", "p.title", "o.content_md",
                    "c.id", "c.title",
                    "p.id", "p.title",
                    "FROM objects o JOIN pages p ON p.id = o.page_id JOIN chapters c ON c.id = p.chapter_id JOIN books b ON b.id = c.book_id",
                    "WHERE o.deleted_at IS NULL AND p.deleted_at IS NULL AND c.deleted_at IS NULL AND b.deleted_at IS NULL" + bookFilter
            ));
        }

        return String.join(" UNION ALL ", branches);
    }

    private String branchSql(
            String typeName,
            String idExpr,
            String titleExpr,
            String matchExpr,
            String chapterIdExpr,
            String chapterTitleExpr,
            String pageIdExpr,
            String pageTitleExpr,
            String fromClause,
            String whereClause
    ) {
        return String.format(
                "SELECT '%s' AS type, %s AS id, %s AS title, "
                        + "ts_headline('simple', COALESCE(%s, ''), plainto_tsquery('simple', :q)) AS snippet, "
                        + "b.id AS book_id, b.title AS book_title, "
                        + "%s AS chapter_id, %s AS chapter_title, "
                        + "%s AS page_id, %s AS page_title, "
                        + "ts_rank(to_tsvector('simple', %s), plainto_tsquery('simple', :q)) AS rank "
                        + "%s %s AND to_tsvector('simple', %s) @@ plainto_tsquery('simple', :q)",
                typeName, idExpr, titleExpr, matchExpr,
                chapterIdExpr, chapterTitleExpr, pageIdExpr, pageTitleExpr,
                matchExpr, fromClause, whereClause, matchExpr
        );
    }
}
