package com.medicare.backend.features.community.repository;

import com.medicare.backend.features.community.entity.ArticleComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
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

    @EntityGraph(attributePaths = {"author", "article"})
    List<ArticleComment> findAllByArticleIdOrderByCreatedAtAsc(Long articleId);
}

