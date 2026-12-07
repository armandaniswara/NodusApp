package com.example.nodus.repository;

import com.example.nodus.entity.Book;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookRepository extends JpaRepository<Book, Long> {

    List<Book> findByUserIdOrderByPositionAsc(Long userId);

    List<Book> findByUserIdAndDeletedAtIsNullOrderByPositionAsc(Long userId);

    @EntityGraph(attributePaths = "user")
    List<Book> findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long userId);

    Page<Book> findByUserIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<Book> findByDeletedAtIsNullOrderByPositionAscIdAsc(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    @Query("""
            SELECT b FROM Book b
            WHERE b.deletedAt IS NULL
            ORDER BY CASE WHEN (:viewerUserId IS NOT NULL AND b.user.id = :viewerUserId) THEN 0 ELSE 1 END ASC,
                     b.position ASC,
                     b.id ASC
            """)
    Page<Book> findAllActiveOrderByOwnerFirst(@Param("viewerUserId") Long viewerUserId, Pageable pageable);

    Optional<Book> findBySlug(String slug);

    Optional<Book> findBySlugAndDeletedAtIsNull(String slug);

    @EntityGraph(attributePaths = "user")
    Optional<Book> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Book b WHERE b.id = :id AND b.deletedAt IS NULL")
    Optional<Book> findActiveByIdForUpdate(@Param("id") Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndDeletedAtIsNull(String slug);

    boolean existsBySlugAndIdNotAndDeletedAtIsNull(String slug, Long id);

    @Query("SELECT COALESCE(MAX(b.position), 0) FROM Book b WHERE b.user.id = :userId AND b.deletedAt IS NULL")
    int findMaxPositionByUserId(@Param("userId") Long userId);
}
