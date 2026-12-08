package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ArticleComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ArticleCommentRepository extends JpaRepository<ArticleComment, Long> {

    interface ArticleCountProjection {
        Long getArticleId();
        Long getCount();
    }

    long countByArticleId(Long articleId);

    @Query("select c.article.id as articleId, count(c.id) as count from ArticleComment c where c.article.id in :articleIds group by c.article.id")
    List<ArticleCountProjection> countByArticleIdIn(@Param("articleIds") Collection<Long> articleIds);

    long countByArticleIdAndDeletedAtIsNull(Long articleId);

    @Query("select c.article.id as articleId, count(c.id) as count from ArticleComment c where c.article.id in :articleIds and c.deletedAt is null group by c.article.id")
    List<ArticleCountProjection> countLiveByArticleIdIn(@Param("articleIds") Collection<Long> articleIds);

    /**
     * Top-level comments of an article, oldest first. A deleted comment stays in
     * the thread as a placeholder while it still has live replies.
     */
    @Query(
            value = """
                    select c from ArticleComment c join fetch c.author
                    where c.article.id = :articleId and c.parent is null
                      and (c.deletedAt is null or exists (
                          select r.id from ArticleComment r where r.parent = c and r.deletedAt is null))
                    order by c.createdAt asc, c.id asc
                    """,
            countQuery = """
                    select count(c) from ArticleComment c
                    where c.article.id = :articleId and c.parent is null
                      and (c.deletedAt is null or exists (
                          select r.id from ArticleComment r where r.parent = c and r.deletedAt is null))
                    """
    )
    Page<ArticleComment> findThreadRoots(@Param("articleId") Long articleId, Pageable pageable);

    @Query("""
            select c from ArticleComment c join fetch c.author
            where c.parent.id in :parentIds and c.deletedAt is null
            order by c.createdAt asc, c.id asc
            """)
    List<ArticleComment> findLiveRepliesByParentIdIn(@Param("parentIds") Collection<Long> parentIds);

    long countByParentIdAndDeletedAtIsNull(Long parentId);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ArticleComment c join fetch c.article join fetch c.author where c.id = :commentId")
    java.util.Optional<ArticleComment> findByIdForUpdate(@Param("commentId") Long commentId);

    @Query("select c.id from ArticleComment c where c.article.id = :articleId and c.deletedAt is null")
    List<Long> findLiveIdsByArticleId(@Param("articleId") Long articleId);

    @EntityGraph(attributePaths = {"author", "article"})
    List<ArticleComment> findAllByArticleIdOrderByCreatedAtAsc(Long articleId);

    @EntityGraph(attributePaths = {"author", "article"})
    List<ArticleComment> findTop100ByArticleIdOrderByCreatedAtAscIdAsc(Long articleId);

    @EntityGraph(attributePaths = {"author", "article"})
    @Query(
            value = "select c from ArticleComment c join fetch c.author join fetch c.article where c.article.id = :articleId order by c.createdAt asc, c.id asc",
            countQuery = "select count(c) from ArticleComment c where c.article.id = :articleId"
    )
    Page<ArticleComment> findPageByArticleIdOrderByCreatedAtAsc(
            @Param("articleId") Long articleId,
            Pageable pageable
    );
}
