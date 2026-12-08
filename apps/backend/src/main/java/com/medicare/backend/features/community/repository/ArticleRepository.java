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

    /** Live feed: pinned articles first (newest pin first), then newest articles. */
    @EntityGraph(attributePaths = "author")
    @Query(
            value = """
                    select a from Article a
                    where a.deletedAt is null
                    order by case when a.pinnedAt is null then 1 else 0 end, a.pinnedAt desc, a.createdAt desc, a.id desc
                    """,
            countQuery = "select count(a) from Article a where a.deletedAt is null"
    )
    Page<Article> findLiveFeed(Pageable pageable);

    /** Live articles of one author, newest first (for the doctor profile). */
    @EntityGraph(attributePaths = "author")
    @Query(
            value = """
                    select a from Article a
                    where a.deletedAt is null and a.author.id = :authorId
                    order by a.createdAt desc, a.id desc
                    """,
            countQuery = "select count(a) from Article a where a.deletedAt is null and a.author.id = :authorId"
    )
    Page<Article> findLiveByAuthor(@org.springframework.data.repository.query.Param("authorId") Long authorId, Pageable pageable);

    long countByPinnedAtIsNotNullAndDeletedAtIsNull();

    long countByAuthorIdAndDeletedAtIsNull(Long authorId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select article from Article article join fetch article.author where article.id = :articleId")
    Optional<Article> findByIdForUpdate(@org.springframework.data.repository.query.Param("articleId") Long articleId);
}
