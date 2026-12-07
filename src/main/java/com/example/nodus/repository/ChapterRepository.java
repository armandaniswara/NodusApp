package com.example.nodus.repository;

import com.example.nodus.entity.Chapter;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChapterRepository extends JpaRepository<Chapter, Long> {

    List<Chapter> findByBookIdOrderByPositionAsc(Long bookId);

    List<Chapter> findByBookIdAndDeletedAtIsNullOrderByPositionAsc(Long bookId);

    List<Chapter> findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long bookId);

    Page<Chapter> findByBookIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long bookId, Pageable pageable);

    Optional<Chapter> findByIdAndDeletedAtIsNull(Long id);

    @Query("SELECT c FROM Chapter c WHERE c.id = :id AND c.deletedAt IS NULL AND c.book.deletedAt IS NULL")
    Optional<Chapter> findActiveById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Chapter c WHERE c.id = :id AND c.deletedAt IS NULL AND c.book.deletedAt IS NULL")
    Optional<Chapter> findActiveByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(MAX(c.position), 0) FROM Chapter c WHERE c.book.id = :bookId AND c.deletedAt IS NULL")
    int findMaxPositionByBookId(@Param("bookId") Long bookId);
}
