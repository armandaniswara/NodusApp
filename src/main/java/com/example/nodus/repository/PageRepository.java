package com.example.nodus.repository;

import com.example.nodus.entity.Page;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface PageRepository extends JpaRepository<Page, Long> {

    List<Page> findByChapterIdOrderByPositionAsc(Long chapterId);

    List<Page> findByChapterIdAndDeletedAtIsNullOrderByPositionAsc(Long chapterId);

    List<Page> findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long chapterId);

    org.springframework.data.domain.Page<Page> findByChapterIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long chapterId, Pageable pageable);

    List<Page> findByChapterIdInAndDeletedAtIsNull(Collection<Long> chapterIds);

    Optional<Page> findByIdAndDeletedAtIsNull(Long id);

    @Query("SELECT p FROM Page p WHERE p.id = :id AND p.deletedAt IS NULL AND p.chapter.deletedAt IS NULL AND p.chapter.book.deletedAt IS NULL")
    Optional<Page> findActiveById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Page p WHERE p.id = :id AND p.deletedAt IS NULL AND p.chapter.deletedAt IS NULL AND p.chapter.book.deletedAt IS NULL")
    Optional<Page> findActiveByIdForUpdate(@Param("id") Long id);

    @Query("SELECT COALESCE(MAX(p.position), 0) FROM Page p WHERE p.chapter.id = :chapterId AND p.deletedAt IS NULL")
    int findMaxPositionByChapterId(@Param("chapterId") Long chapterId);
}
