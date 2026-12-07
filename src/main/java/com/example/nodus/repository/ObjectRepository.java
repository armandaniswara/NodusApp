package com.example.nodus.repository;

import com.example.nodus.entity.Object;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ObjectRepository extends JpaRepository<Object, Long> {

    List<Object> findByPageIdOrderByPositionAsc(Long pageId);

    List<Object> findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long pageId);

    Page<Object> findByPageIdAndDeletedAtIsNullOrderByPositionAscIdAsc(Long pageId, Pageable pageable);

    List<Object> findByPageIdInAndDeletedAtIsNull(Collection<Long> pageIds);

    @Query("SELECT o FROM Object o WHERE o.id = :id AND o.deletedAt IS NULL AND o.page.deletedAt IS NULL AND o.page.chapter.deletedAt IS NULL AND o.page.chapter.book.deletedAt IS NULL")
    Optional<Object> findActiveById(@Param("id") Long id);

    @Query("SELECT COALESCE(MAX(o.position), 0) FROM Object o WHERE o.page.id = :pageId AND o.deletedAt IS NULL")
    int findMaxPositionByPageId(@Param("pageId") Long pageId);
}
