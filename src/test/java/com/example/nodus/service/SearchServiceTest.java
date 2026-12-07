package com.example.nodus.service;

import com.example.nodus.dto.PagedResponse;
import com.example.nodus.dto.SearchPathResponse;
import com.example.nodus.dto.SearchResultResponse;
import com.example.nodus.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;

    @InjectMocks
    private SearchService searchService;

    @Test
    void searchRejectsTooShortOrBlankQuery() {
        assertThatThrownBy(() -> searchService.search(null, null, null, 1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> searchService.search(" a ", null, null, 1, 20))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void searchRejectsUnknownTypeFilter() {
        assertThatThrownBy(() -> searchService.search("Nodus", "page,invalid", null, 1, 20))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchReturnsPagedMatchesForValidQueryAndTypes() {
        SearchResultResponse row = new SearchResultResponse(
                "object",
                10L,
                "Halaman A",
                "# Halo <b>Nodus</b>",
                new SearchPathResponse(1L, "Buku Satu", 2L, "Bab 1", 3L, "Halaman A")
        );

        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(1L);
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of(row));

        PagedResponse<SearchResultResponse> result = searchService.search("Nodus", "page,object", 1L, 1, 20);

        assertThat(result.totalItems()).isEqualTo(1L);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().type()).isEqualTo("object");
        assertThat(result.items().getFirst().path().bookId()).isEqualTo(1L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchDefaultsToAllEntityTypesWhenTypeBlankAndOmitsBookFilterWhenNull() {
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(25L);
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());

        PagedResponse<SearchResultResponse> result = searchService.search("  PostgreSQL  ", "   ", null, 2, 10);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> paramCaptor = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbcTemplate).queryForObject(sqlCaptor.capture(), paramCaptor.capture(), eq(Long.class));

        String countSql = sqlCaptor.getValue();
        assertThat(countSql)
                .contains("'book' AS type")
                .contains("'chapter' AS type")
                .contains("'page' AS type")
                .contains("'object' AS type")
                .contains(":includeBook = TRUE")
                .contains(":filterByBook = FALSE");
        assertThat(paramCaptor.getValue().getValue("q")).isEqualTo("PostgreSQL");
        assertThat(paramCaptor.getValue().getValue("includeBook")).isEqualTo(true);
        assertThat(paramCaptor.getValue().getValue("includeChapter")).isEqualTo(true);
        assertThat(paramCaptor.getValue().getValue("includePage")).isEqualTo(true);
        assertThat(paramCaptor.getValue().getValue("includeObject")).isEqualTo(true);
        assertThat(paramCaptor.getValue().getValue("filterByBook")).isEqualTo(false);
        assertThat(paramCaptor.getValue().getValue("bookId")).isNull();
        assertThat(paramCaptor.getValue().getValue("limit")).isEqualTo(10);
        assertThat(paramCaptor.getValue().getValue("offset")).isEqualTo(10L);
        assertThat(result.totalItems()).isEqualTo(25L);
        assertThat(result.totalPages()).isEqualTo(3);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchHandlesNullTotalCountAndRejectsInvalidPaginationBounds() {
        when(jdbcTemplate.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(null);
        when(jdbcTemplate.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());

        PagedResponse<SearchResultResponse> result = searchService.search("Nodus", "book", 5L, 1, 20);
        assertThat(result.totalItems()).isZero();
        assertThat(result.totalPages()).isZero();

        assertThatThrownBy(() -> searchService.search("Nodus", "book", null, 0, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> searchService.search("Nodus", "book", null, 1, 101))
                .isInstanceOf(BadRequestException.class);
    }
}
