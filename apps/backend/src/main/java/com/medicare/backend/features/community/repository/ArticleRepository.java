package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.Article;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ArticleRepository extends JpaRepository<Article, Long> {
    @EntityGraph(attributePaths = "author")
    List<Article> findTop100ByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = "author")
    Page<Article> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select article from Article article join fetch article.author where article.id = :articleId")
    Optional<Article> findByIdForUpdate(@org.springframework.data.repository.query.Param("articleId") Long articleId);
}
